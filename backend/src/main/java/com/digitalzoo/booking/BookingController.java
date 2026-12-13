package com.digitalzoo.booking;

import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.ticket.TicketSigner;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class BookingController {
    public record Line(@NotBlank String categoryId,@Min(1) @Max(20) int quantity) { }
    public record Create(@NotBlank String visitDayId,@NotNull @Size(min=1,max=20) List<@Valid Line> lines) { }
    public record Payment(@NotNull @Pattern(regexp="COLLECTION|REFUND") String entryType,@NotNull @DecimalMin(value="0",inclusive=false) @Digits(integer=10,fraction=2) BigDecimal amount,@Size(max=120) String externalReference,String collectionId) { }
    public record Scan(@NotBlank @Size(max=1000) String token) { @Override public String toString(){return "Scan[REDACTED]";} }
    private final JdbcTemplate sql;private final BookingService service;private final TicketSigner signer;
    public BookingController(JdbcTemplate sql,BookingService service,TicketSigner signer) { this.sql=sql;this.service=service;this.signer=signer; }
    private boolean manager(CurrentUser actor){return service.manager(actor);}
    private static final String COLUMNS="SELECT b.id,b.reference,b.visitor_id AS visitorId,b.visit_day_id AS visitDayId,b.status,b.payment_status AS paymentStatus,b.total_amount AS totalAmount,b.currency,b.visitor_count AS visitorCount,b.confirmed_at AS confirmedAt,b.cancelled_at AS cancelledAt,d.visit_date AS visitDate,d.cancellation_cutoff_at AS cancellationCutoffAt";
    @PostMapping("/bookings") @PreAuthorize("hasRole('VISITOR') and hasAuthority('booking.create')") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> create(@Valid @RequestBody Create body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor) { return get(service.book(body,key,actor),actor); }
    @GetMapping("/bookings") public SqlPage list(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search) { if(search.length()>120) throw new ApiException(400,"INVALID_SEARCH","Search is too long");return SqlPage.query(sql,COLUMNS," FROM ticket_bookings b JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE (?=TRUE OR b.visitor_id=?) AND b.reference LIKE ?","b.confirmed_at DESC,b.id",page,size,manager(actor),actor.id(),"%"+search+"%"); }
    @GetMapping("/bookings/{id}") public Map<String,Object> get(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        var booking=sql.query(COLUMNS+" FROM ticket_bookings b JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE b.id=?",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Booking"));service.owner(actor,booking);booking.remove("visitorId");
        booking.put("netCollected",service.netPayments(id));booking.put("paymentMethod","PAY_AT_GATE");
        booking.put("tickets",sql.query("SELECT id,category_name_snapshot AS categoryName,unit_price AS unitPrice,status,used_at AS usedAt FROM booking_tickets WHERE booking_id=? ORDER BY id",SqlPage.row(),id));
        booking.put("payments",sql.query("SELECT p.id,p.entry_type AS entryType,p.amount,p.currency,p.method,p.external_reference AS externalReference,p.occurred_at AS occurredAt,u.display_name AS recordedBy,p.collection_id AS collectionId FROM booking_payments p JOIN users u ON u.id=p.recorded_by WHERE p.booking_id=? ORDER BY p.occurred_at,p.id",SqlPage.row(),id));return booking;
    }
    @PostMapping("/bookings/{id}/cancel") public void cancel(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor){service.cancel(id,actor);}
    @PostMapping("/bookings/{id}/payments") @PreAuthorize("(hasRole('ADMIN') or hasRole('STAFF')) and (hasAuthority('ticket.payment.collect') or hasAuthority('ticket.payment.refund'))") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> payment(@PathVariable String id,@Valid @RequestBody Payment body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor){return Map.of("id",service.payment(id,body,key,actor));}
    @GetMapping("/tickets/{id}/payload") public ResponseEntity<Map<String,Object>> payload(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor){var ticket=service.ticket(id,actor);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("ticketId",id,"payload",signer.sign(id,(java.time.LocalDate)ticket.get("visitDate"),ticket.get("keyId").toString())));}
    @GetMapping("/tickets/{id}/qr") public ResponseEntity<byte[]> qr(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor){var ticket=service.ticket(id,actor);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_PNG).body(QrCodes.png(signer.sign(id,(java.time.LocalDate)ticket.get("visitDate"),ticket.get("keyId").toString())));}
    @PostMapping("/tickets/verify") @PreAuthorize("(hasRole('ADMIN') or hasRole('STAFF')) and hasAuthority('ticket.verify')")
    public ResponseEntity<BookingService.Verification> verify(@Valid @RequestBody Scan body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor){var result=service.verify(body,key,actor);return ResponseEntity.status(result.result().equals("ACCEPTED")?200:409).cacheControl(CacheControl.noStore()).body(result);}
}
