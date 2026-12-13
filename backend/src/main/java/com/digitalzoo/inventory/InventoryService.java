package com.digitalzoo.inventory;

import com.digitalzoo.common.*;
import com.digitalzoo.auth.SessionStore;
import com.digitalzoo.audit.AuditService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {
    private final JdbcTemplate sql;private final AuditService audit;private final BusinessClock clock;
    public InventoryService(JdbcTemplate sql,AuditService audit,BusinessClock clock) { this.sql=sql;this.audit=audit;this.clock=clock; }
    public LocalDate currentDate(){return clock.date();}
    public void lockItem(String id) { sql.queryForList("SELECT id FROM inventory_items WHERE id=? FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Inventory item")); }
    public static void key(String value) { if(value==null||value.isBlank()||value.length()>120) throw new ApiException(400,"IDEMPOTENCY_KEY_REQUIRED","Provide an Idempotency-Key up to 120 characters"); }
    @Transactional public String receive(InventoryController.Receipt body,String key,String actor) {
        key(key);lockItem(body.itemId());byte[] hash=SessionStore.hash(body.toString());var previous=sql.queryForList("SELECT id,request_hash FROM inventory_stock_transactions WHERE operation_key=?",key);
        if(!previous.isEmpty()) return replay(previous,hash);
        if(body.expiryDate()!=null&&body.expiryDate().isBefore(currentDate())) throw new ApiException(400,"EXPIRED_RECEIPT","New receipts must not already be expired");
        String kind=sql.queryForObject("SELECT kind FROM inventory_items WHERE id=? AND active=TRUE",String.class,body.itemId());if(kind.equals("MEDICINE")&&body.expiryDate()==null) throw new ApiException(400,"EXPIRY_REQUIRED","Medicine receipts require an expiry date");
        String batch=UUID.randomUUID().toString();sql.update("INSERT INTO inventory_batches(id,item_id,batch_number,expiry_date,supplier_name,supplier_reference,received_at) VALUES(?,?,?,?,?,?,UTC_TIMESTAMP(6))",batch,body.itemId(),body.batchNumber(),body.expiryDate(),body.supplierName(),body.supplierReference());
        String result=journal(batch,"RECEIPT",body.quantity(),body.reason(),actor,key,hash);refreshAlert(body.itemId());return result;
    }
    @Transactional public String adjust(String batch,InventoryController.Adjust body,String key,String actor) {
        key(key);String item=sql.queryForList("SELECT item_id FROM inventory_batches WHERE id=?",String.class,batch).stream().findFirst().orElseThrow(()->ApiException.notFound("Stock batch"));lockItem(item);
        byte[] hash=SessionStore.hash(batch+body.toString());var previous=sql.queryForList("SELECT id,request_hash FROM inventory_stock_transactions WHERE operation_key=?",key);if(!previous.isEmpty()) return replay(previous,hash);
        BigDecimal delta=body.type().equals("ADJUST_IN")?body.quantity():body.quantity().negate();String result=journal(batch,body.type(),delta,body.reason(),actor,key,hash);refreshAlert(item);return result;
    }
    private String replay(List<Map<String,Object>> previous,byte[] hash) { if(!java.security.MessageDigest.isEqual((byte[])previous.getFirst().get("request_hash"),hash)) throw ApiException.conflict("Operation key belongs to a different stock request");return previous.getFirst().get("id").toString(); }
    private String journal(String batch,String type,BigDecimal delta,String reason,String actor,String operation,byte[] hash) {
        var row=sql.queryForMap("SELECT available_quantity,expiry_date FROM inventory_batches WHERE id=? FOR UPDATE",batch);BigDecimal balance=(BigDecimal)row.get("available_quantity");
        if(delta.signum()<0&&balance.add(delta).signum()<0) throw ApiException.conflict("Insufficient stock in this batch");
        if((type.equals("DISPENSE")||type.equals("FEEDING"))&&row.get("expiry_date")!=null&&((java.sql.Date)row.get("expiry_date")).toLocalDate().isBefore(currentDate())) throw ApiException.conflict("Expired stock cannot be used");
        sql.update("UPDATE inventory_batches SET available_quantity=available_quantity+? WHERE id=?",delta,batch);String id=UUID.randomUUID().toString();
        sql.update("INSERT INTO inventory_stock_transactions(id,batch_id,transaction_type,quantity_delta,reason,performed_by,operation_key,request_hash,created_at) VALUES(?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",id,batch,type,delta,reason,actor,operation,hash);audit.record(actor,"STOCK_"+type,"INVENTORY","STOCK_TRANSACTION",id);return id;
    }
    /** Caller holds its care task lock. Whole allocation and care completion share the SQL transaction. */
    public List<Allocation> consume(String item,BigDecimal quantity,String type,String operation,String actor) {
        lockItem(item);if(quantity.signum()<=0) throw new ApiException(400,"INVALID_QUANTITY","Quantity must be positive");
        var batches=sql.queryForList("SELECT id,available_quantity FROM inventory_batches WHERE item_id=? AND available_quantity>0 AND (expiry_date IS NULL OR expiry_date>=?) ORDER BY expiry_date IS NULL,expiry_date,id FOR UPDATE",item,currentDate());
        BigDecimal total=batches.stream().map(row->(BigDecimal)row.get("available_quantity")).reduce(BigDecimal.ZERO,BigDecimal::add);if(total.compareTo(quantity)<0) throw ApiException.conflict("Insufficient unexpired inventory; no stock was deducted");
        List<Allocation> allocations=new ArrayList<>();BigDecimal remaining=quantity;
        for(var batch:batches) { if(remaining.signum()==0) break;BigDecimal amount=remaining.min((BigDecimal)batch.get("available_quantity"));String batchId=batch.get("id").toString();String transaction=journal(batchId,type,amount.negate(),"Care task "+operation,actor,operation+":"+batchId,SessionStore.hash(operation+":"+batchId+":"+amount.toPlainString()));allocations.add(new Allocation(transaction,amount));remaining=remaining.subtract(amount); }
        refreshAlert(item);return allocations;
    }
    public record Allocation(String transactionId,BigDecimal quantity) { }
    public void refreshAlert(String item) {
        BigDecimal balance=sql.queryForObject("SELECT COALESCE(SUM(available_quantity),0) FROM inventory_batches WHERE item_id=? AND (expiry_date IS NULL OR expiry_date>=?)",BigDecimal.class,item,currentDate());
        var data=sql.queryForMap("SELECT name,minimum_quantity,active FROM inventory_items WHERE id=?",item);boolean low=Boolean.TRUE.equals(data.get("active"))&&balance.compareTo((BigDecimal)data.get("minimum_quantity"))<=0;
        sql.update("INSERT INTO operational_alerts(id,source_key,kind,resource_id,message,active,created_at) VALUES(?,?,'LOW_STOCK',?,?,?,UTC_TIMESTAMP(6)) ON DUPLICATE KEY UPDATE message=VALUES(message),active=VALUES(active)",UUID.randomUUID().toString(),"stock:"+item,item,"Low stock: "+data.get("name"),low);
    }
}
