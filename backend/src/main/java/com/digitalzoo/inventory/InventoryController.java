package com.digitalzoo.inventory;

import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import com.digitalzoo.audit.AuditService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/inventory")
public class InventoryController {
    public record Item(@NotBlank @Size(max=32) String code,@NotBlank @Size(max=160) String name,@NotNull @Pattern(regexp="FOOD|MEDICINE|SUPPLY") String kind,@NotBlank @Size(max=24) String unit,@Size(max=80) String strength,@NotNull @DecimalMin("0") @Digits(integer=15,fraction=3) BigDecimal minimumQuantity,boolean active,Long version) { }
    public record Receipt(@NotBlank String itemId,@NotBlank @Size(max=80) String batchNumber,LocalDate expiryDate,@NotBlank @Size(max=160) String supplierName,@Size(max=120) String supplierReference,@NotNull @DecimalMin(value="0",inclusive=false) @Digits(integer=15,fraction=3) BigDecimal quantity,@NotBlank @Size(max=500) String reason) { }
    public record Adjust(@NotNull @Pattern(regexp="ADJUST_IN|ADJUST_OUT|EXPIRED_DISPOSAL") String type,@NotNull @DecimalMin(value="0",inclusive=false) @Digits(integer=15,fraction=3) BigDecimal quantity,@NotBlank @Size(max=500) String reason) { }
    private final JdbcTemplate sql;private final InventoryService service;private final AuditService audit;
    public InventoryController(JdbcTemplate sql,InventoryService service,AuditService audit) { this.sql=sql;this.service=service;this.audit=audit; }
    private static final String COLUMNS="SELECT i.id,i.code,i.name,i.kind,i.unit,i.strength,i.minimum_quantity AS minimumQuantity,i.active,i.version,COALESCE(balance.quantity,0) AS availableQuantity";
    private static final String FROM=" FROM inventory_items i LEFT JOIN (SELECT item_id,SUM(available_quantity) AS quantity FROM inventory_batches WHERE expiry_date IS NULL OR expiry_date>=? GROUP BY item_id) balance ON balance.item_id=i.id";
    @GetMapping("/items") @PreAuthorize("hasAuthority('inventory.read')") public SqlPage items(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="") String kind) {
        if(search.length()>120||kind.length()>16) throw new ApiException(400,"INVALID_FILTER","Invalid inventory filter");return SqlPage.query(sql,COLUMNS,FROM+" WHERE (i.name LIKE ? OR i.code LIKE ?) AND (?='' OR i.kind=?)","i.name,i.id",page,size,service.currentDate(),"%"+search+"%","%"+search+"%",kind,kind);
    }
    @GetMapping("/items/{id}") @PreAuthorize("hasAuthority('inventory.read')") public Map<String,Object> get(@PathVariable String id) { return sql.query(COLUMNS+FROM+" WHERE i.id=?",SqlPage.row(),service.currentDate(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Inventory item")); }
    @PostMapping("/items") @PreAuthorize("hasAuthority('inventory.adjust')") @Transactional @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody Item body,@AuthenticationPrincipal CurrentUser actor) {
        String id=UUID.randomUUID().toString();sql.update("INSERT INTO inventory_items(id,code,name,kind,unit,strength,minimum_quantity,active,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,body.code(),body.name(),body.kind(),body.unit(),body.strength(),body.minimumQuantity(),body.active());service.refreshAlert(id);audit.record(actor.id(),"INVENTORY_ITEM_CREATED","INVENTORY","ITEM",id);return get(id);
    }
    @PutMapping("/items/{id}") @PreAuthorize("hasAuthority('inventory.adjust')") @Transactional
    public Map<String,Object> update(@PathVariable String id,@Valid @RequestBody Item body,@AuthenticationPrincipal CurrentUser actor) {
        service.lockItem(id);var current=get(id);if(!current.get("unit").equals(body.unit())||!current.get("kind").equals(body.kind())) throw ApiException.conflict("Stock unit and item category are immutable; create a distinct item");
        if(body.version()==null||sql.update("UPDATE inventory_items SET code=?,name=?,strength=?,minimum_quantity=?,active=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND version=?",body.code(),body.name(),body.strength(),body.minimumQuantity(),body.active(),id,body.version())!=1) throw ApiException.conflict("Item changed; reload before saving");service.refreshAlert(id);audit.record(actor.id(),"INVENTORY_ITEM_UPDATED","INVENTORY","ITEM",id);return get(id);
    }
    @GetMapping("/batches") @PreAuthorize("hasAuthority('inventory.read')") public SqlPage batches(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String itemId) { return SqlPage.query(sql,"SELECT b.id,b.item_id AS itemId,i.name AS itemName,i.unit,b.batch_number AS batchNumber,b.expiry_date AS expiryDate,b.supplier_name AS supplierName,b.available_quantity AS availableQuantity,b.received_at AS receivedAt"," FROM inventory_batches b JOIN inventory_items i ON i.id=b.item_id WHERE (?='' OR b.item_id=?)","b.expiry_date IS NULL,b.expiry_date,b.id",page,size,itemId,itemId); }
    @PostMapping("/receipts") @PreAuthorize("hasAuthority('inventory.adjust')") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> receipt(@Valid @RequestBody Receipt body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor) { return Map.of("transactionId",service.receive(body,key,actor.id())); }
    @PostMapping("/batches/{id}/adjustments") @PreAuthorize("hasAuthority('inventory.adjust')") public Map<String,Object> adjust(@PathVariable String id,@Valid @RequestBody Adjust body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor) { return Map.of("transactionId",service.adjust(id,body,key,actor.id())); }
    @GetMapping("/transactions") @PreAuthorize("hasAuthority('inventory.read')") public SqlPage transactions(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String itemId) { return SqlPage.query(sql,"SELECT t.id,i.name AS itemName,b.batch_number AS batchNumber,t.transaction_type AS transactionType,t.quantity_delta AS quantityDelta,i.unit,t.reason,t.created_at AS createdAt,u.display_name AS performedBy"," FROM inventory_stock_transactions t JOIN inventory_batches b ON b.id=t.batch_id JOIN inventory_items i ON i.id=b.item_id JOIN users u ON u.id=t.performed_by WHERE (?='' OR i.id=?)","t.created_at DESC,t.id",page,size,itemId,itemId); }
    @GetMapping("/alerts") @PreAuthorize("hasAuthority('inventory.read')") public List<Map<String,Object>> alerts() { return sql.query("SELECT id,kind,resource_id AS resourceId,message,created_at AS createdAt FROM operational_alerts WHERE active=TRUE AND kind IN ('LOW_STOCK','EXPIRING_STOCK') ORDER BY created_at DESC LIMIT 100",SqlPage.row()); }
}
