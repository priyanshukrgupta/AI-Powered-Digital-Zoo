package com.digitalzoo.booking;

import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.ticket.TicketSigner;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.auth.SessionStore;
import com.digitalzoo.inventory.InventoryService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class BookingService {
    private final JdbcTemplate sql;private final AuditService audit;private final ResourceAccess access;private final TicketSigner signer;private final BusinessClock clock;private final com.digitalzoo.notification.NotificationService notifications;
    public BookingService(JdbcTemplate sql,AuditService audit,ResourceAccess access,TicketSigner signer,com.digitalzoo.notification.NotificationService notifications,BusinessClock clock) { this.sql=sql;this.audit=audit;this.access=access;this.signer=signer;this.notifications=notifications;this.clock=clock; }
    public Map<String,Object> dayLock(String id) { return sql.query("SELECT id,visit_date AS visitDate,capacity,reserved_count AS reservedCount,booking_open AS bookingOpen,booking_closes_at AS bookingClosesAt,cancellation_cutoff_at AS cancellationCutoffAt,version FROM zoo_visit_days WHERE id=? FOR UPDATE",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Visit day")); }
    public Map<String,Object> bookingLock(String id) {
        String day=sql.queryForList("SELECT visit_day_id FROM ticket_bookings WHERE id=?",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Booking"));dayLock(day);
        return sql.query("SELECT id,reference,visitor_id AS visitorId,visit_day_id AS visitDayId,status,payment_status AS paymentStatus,total_amount AS totalAmount,currency,visitor_count AS visitorCount,confirmed_at AS confirmedAt FROM ticket_bookings WHERE id=? FOR UPDATE",SqlPage.row(),id).getFirst();
    }
    public boolean manager(CurrentUser actor) { return (actor.roles().contains("ADMIN")||actor.roles().contains("STAFF"))&&(actor.has("booking.manage")||actor.has("ticket.payment.collect")||actor.has("ticket.payment.refund")); }
    public void owner(CurrentUser actor,Map<String,Object> booking) { if(!actor.id().equals(booking.get("visitorId"))&&!manager(actor)) throw ResourceAccess.denied(); }
    @Transactional(isolation=Isolation.READ_COMMITTED) public String book(BookingController.Create body,String operation,CurrentUser actor) {
        InventoryService.key(operation);var day=dayLock(body.visitDayId());var quantities=new TreeMap<String,Integer>();for(var line:body.lines()) quantities.merge(line.categoryId(),line.quantity(),Integer::sum);int count=quantities.values().stream().mapToInt(Integer::intValue).sum();if(count>20) throw new ApiException(400,"BOOKING_LIMIT","Book at most twenty people in one booking");
        byte[] hash=SessionStore.hash(body.visitDayId()+quantities.toString());var prior=sql.queryForList("SELECT id,request_hash FROM ticket_bookings WHERE visitor_id=? AND idempotency_key=?",actor.id(),operation);
        if(!prior.isEmpty()) { if(!java.security.MessageDigest.isEqual((byte[])prior.getFirst().get("request_hash"),hash)) throw ApiException.conflict("Operation key belongs to a different booking request");return prior.getFirst().get("id").toString(); }
        if(!Boolean.TRUE.equals(day.get("bookingOpen"))||((LocalDate)day.get("visitDate")).isBefore(clock.date())||!((Instant)day.get("bookingClosesAt")).isAfter(clock.instant())) throw ApiException.conflict("Booking is closed for this visit day");
        if(((Number)day.get("reservedCount")).intValue()+count>((Number)day.get("capacity")).intValue()) throw ApiException.conflict("There is not enough visitor capacity for this date");
        List<Map<String,Object>> categories=new ArrayList<>();BigDecimal total=BigDecimal.ZERO;String currency=null;
        for(var line:quantities.entrySet()) { var category=sql.queryForList("SELECT id,name,price,currency FROM ticket_categories WHERE id=? AND active=TRUE FOR UPDATE",line.getKey()).stream().findFirst().orElseThrow(()->ApiException.notFound("Active ticket category"));categories.add(category);String unitCurrency=category.get("currency").toString();if(currency!=null&&!currency.equals(unitCurrency)) throw new ApiException(400,"MIXED_CURRENCIES","Choose categories in the same currency");currency=unitCurrency;total=total.add(((BigDecimal)category.get("price")).multiply(BigDecimal.valueOf(line.getValue()))); }
        String id=UUID.randomUUID().toString(),reference="ZOO-"+UUID.randomUUID().toString().replace("-","").substring(0,20).toUpperCase(Locale.ROOT);
        sql.update("INSERT INTO ticket_bookings(id,reference,visitor_id,visit_day_id,payment_status,total_amount,currency,visitor_count,idempotency_key,request_hash,confirmed_at) VALUES(?,?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",id,reference,actor.id(),body.visitDayId(),total.signum()==0?"NOT_REQUIRED":"PENDING",total,currency,count,operation,hash);
        for(var category:categories) for(int i=0;i<quantities.get(category.get("id").toString());i++) sql.update("INSERT INTO booking_tickets(id,booking_id,category_id,category_name_snapshot,unit_price,issued_at,signing_key_id) VALUES(?,?,?,?,?,UTC_TIMESTAMP(6),?)",UUID.randomUUID().toString(),id,category.get("id"),category.get("name"),category.get("price"),signer.currentKeyId());
        sql.update("UPDATE zoo_visit_days SET reserved_count=reserved_count+?,version=version+1 WHERE id=?",count,body.visitDayId());notifications.targeted("booking:"+id,"Booking confirmed",reference+" is reserved. Payment: "+(total.signum()==0?"not required":"pending at the gate"),"TICKET",null,List.of(actor.id()));audit.record(actor.id(),"BOOKING_CONFIRMED","BOOKING","BOOKING",id);return id;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED) public void cancel(String id,CurrentUser actor) {
        var booking=bookingLock(id);owner(actor,booking);if(booking.get("status").equals("CANCELLED")) return;
        var day=dayLock(booking.get("visitDayId").toString());if(!((Instant)day.get("cancellationCutoffAt")).isAfter(clock.instant())) throw ApiException.conflict("The cancellation cutoff has passed");
        if(sql.queryForObject("SELECT COUNT(*) FROM booking_tickets WHERE booking_id=? AND status='USED'",Integer.class,id)>0) throw ApiException.conflict("A booking with an admitted ticket cannot be cancelled");
        BigDecimal collected=netPayments(id);sql.update("UPDATE ticket_bookings SET status='CANCELLED',cancelled_at=UTC_TIMESTAMP(6),payment_status=? WHERE id=?",collected.signum()>0?"REFUND_PENDING":booking.get("paymentStatus"),id);
        sql.update("UPDATE booking_tickets SET status='CANCELLED' WHERE booking_id=? AND status='ISSUED'",id);sql.update("UPDATE zoo_visit_days SET reserved_count=reserved_count-?,version=version+1 WHERE id=?",booking.get("visitorCount"),booking.get("visitDayId"));notifications.targeted("booking-cancel:"+id,"Booking cancelled",booking.get("reference")+" is cancelled."+(collected.signum()>0?" An actual cashier refund is pending.":""),"TICKET",null,List.of(booking.get("visitorId").toString()));audit.record(actor.id(),"BOOKING_CANCELLED","BOOKING","BOOKING",id);
    }
    public BigDecimal netPayments(String booking) { return sql.queryForObject("SELECT COALESCE(SUM(CASE WHEN entry_type='COLLECTION' THEN amount ELSE -amount END),0) FROM booking_payments WHERE booking_id=?",BigDecimal.class,booking); }
    @Transactional(isolation=Isolation.READ_COMMITTED) public String payment(String id,BookingController.Payment body,String key,CurrentUser actor) {
        InventoryService.key(key);var booking=bookingLock(id);byte[] hash=SessionStore.hash(id+body.toString());var previous=sql.queryForList("SELECT id,request_hash FROM booking_payments WHERE operation_key=?",key);if(!previous.isEmpty()) { if(!java.security.MessageDigest.isEqual((byte[])previous.getFirst().get("request_hash"),hash)) throw ApiException.conflict("This payment key belongs to another request");return previous.getFirst().get("id").toString(); }
        BigDecimal net=netPayments(id),total=(BigDecimal)booking.get("totalAmount");
        if(body.entryType().equals("COLLECTION")) { if(!actor.has("ticket.payment.collect")) throw ResourceAccess.denied();if(!booking.get("status").equals("CONFIRMED")||body.collectionId()!=null||net.add(body.amount()).compareTo(total)>0) throw ApiException.conflict("Collection exceeds the outstanding amount or booking is cancelled"); }
        else { if(!actor.has("ticket.payment.refund")) throw ResourceAccess.denied();if(!booking.get("status").equals("CANCELLED")||body.collectionId()==null) throw ApiException.conflict("Refunds require a cancelled booking and an actual collection reference");
            var collection=sql.queryForList("SELECT amount FROM booking_payments WHERE id=? AND booking_id=? AND entry_type='COLLECTION'",BigDecimal.class,body.collectionId(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Collection"));BigDecimal refunded=sql.queryForObject("SELECT COALESCE(SUM(amount),0) FROM booking_payments WHERE collection_id=? AND entry_type='REFUND'",BigDecimal.class,body.collectionId());if(body.amount().compareTo(net)>0||refunded.add(body.amount()).compareTo(collection)>0) throw ApiException.conflict("Refund exceeds the actual unrefunded collection");
        }
        String payment=UUID.randomUUID().toString();sql.update("INSERT INTO booking_payments(id,booking_id,entry_type,amount,currency,method,external_reference,recorded_by,occurred_at,operation_key,request_hash,collection_id) VALUES(?,?,?,?,?,'CASH',?,?,UTC_TIMESTAMP(6),?,?,?)",payment,id,body.entryType(),body.amount(),booking.get("currency"),body.externalReference(),actor.id(),key,hash,body.collectionId());
        BigDecimal after=body.entryType().equals("COLLECTION")?net.add(body.amount()):net.subtract(body.amount());String state=booking.get("status").equals("CANCELLED")?(after.signum()==0?"REFUNDED":"REFUND_PENDING"):(after.compareTo(total)==0?"PAID":"PENDING");sql.update("UPDATE ticket_bookings SET payment_status=? WHERE id=?",state,id);notifications.targeted("payment:"+payment,"Cash entry recorded",booking.get("reference")+": "+body.entryType()+" "+body.amount()+" "+booking.get("currency")+" recorded. Status: "+state,"TICKET",null,List.of(booking.get("visitorId").toString()));audit.record(actor.id(),"PAYMENT_"+body.entryType(),"BOOKING","PAYMENT",payment);return payment;
    }
    public Map<String,Object> ticket(String ticket,CurrentUser actor) {
        var row=sql.query("SELECT t.id,t.booking_id AS bookingId,t.category_name_snapshot AS categoryName,t.unit_price AS unitPrice,t.status,t.used_at AS usedAt,t.signing_key_id AS keyId,b.visitor_id AS visitorId,b.reference,b.payment_status AS paymentStatus,d.visit_date AS visitDate FROM booking_tickets t JOIN ticket_bookings b ON b.id=t.booking_id JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE t.id=?",SqlPage.row(),ticket).stream().findFirst().orElseThrow(()->ApiException.notFound("Ticket"));owner(actor,row);row.remove("visitorId");return row;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED) public Verification verify(BookingController.Scan body,String key,CurrentUser actor) {
        InventoryService.key(key);var payload=signer.verify(body.token());String bookingId=sql.queryForList("SELECT booking_id FROM booking_tickets WHERE id=?",String.class,payload.id()).stream().findFirst().orElseThrow(()->ApiException.notFound("Ticket"));var booking=bookingLock(bookingId);
        var ticket=sql.query("SELECT t.id,t.status,t.signing_key_id AS keyId,d.visit_date AS visitDate FROM booking_tickets t JOIN ticket_bookings b ON b.id=t.booking_id JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE t.id=? FOR UPDATE",SqlPage.row(),payload.id()).getFirst();
        var replay=sql.queryForList("SELECT ticket_id,result,reason_code FROM ticket_verifications WHERE operation_key=?",key);if(!replay.isEmpty()) {var previous=replay.getFirst();if(!payload.id().equals(previous.get("ticket_id"))) throw ApiException.conflict("Operation key belongs to a different scan");return new Verification(previous.get("result").toString(),previous.get("reason_code")==null?"ACCEPTED":previous.get("reason_code").toString(),true);}
        String reason=null;if(!payload.date().equals(ticket.get("visitDate"))||!payload.keyId().equals(ticket.get("keyId"))) reason="TICKET_DATA_MISMATCH";
        else if(!clock.date().equals(payload.date())) reason="WRONG_VISIT_DATE";
        else if(!booking.get("status").equals("CONFIRMED")) reason="BOOKING_CANCELLED";
        else if(!Set.of("PAID","NOT_REQUIRED").contains(booking.get("paymentStatus").toString())) reason="PAYMENT_PENDING";
        else if(!ticket.get("status").equals("ISSUED")) reason="TICKET_ALREADY_USED";
        String result=reason==null?"ACCEPTED":"REJECTED";
        if(reason==null) sql.update("UPDATE booking_tickets SET status='USED',used_at=UTC_TIMESTAMP(6) WHERE id=? AND status='ISSUED'",payload.id());
        sql.update("INSERT INTO ticket_verifications(id,ticket_id,verified_by,attempted_at,result,reason_code,operation_key) VALUES(?,?,?,UTC_TIMESTAMP(6),?,?,?)",UUID.randomUUID().toString(),payload.id(),actor.id(),result,reason,key);audit.record(actor.id(),"TICKET_"+result,"BOOKING","TICKET",payload.id());return new Verification(result,reason==null?"ACCEPTED":reason,false);
    }
    public record Verification(String result,String reasonCode,boolean alreadyApplied) { }
}
