package com.digitalzoo.integration;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class AdmissionEventsIT extends IntegrationSupport {
 @org.springframework.test.context.bean.override.mockito.MockitoSpyBean com.digitalzoo.common.BusinessClock clock;
 String category(Account admin){return create("/ticket-categories",Map.of("code",code(),"name","Fixture admission","price",120.50,"currency","INR","active",true),admin).get("id").asText();}
 String day(Account admin,int capacity,boolean today){
  LocalDate date;do {date=LocalDate.now(ZoneOffset.UTC).plusDays(java.util.concurrent.ThreadLocalRandom.current().nextInt(30,20000));}while(jdbc.queryForObject("SELECT COUNT(*) FROM zoo_visit_days WHERE visit_date=?",Integer.class,date)>0);
  // Each test owns an additive day. Control the business date instead of rewriting an earlier run's cutoff.
  if(today)org.mockito.Mockito.doReturn(date).when(clock).date();
  return create("/visit-days",Map.of("visitDate",date.toString(),"capacity",capacity,"bookingOpen",true,"bookingClosesAt",Instant.now().plusSeconds(7200).toString(),"cancellationCutoffAt",Instant.now().plusSeconds(3600).toString()),admin).get("id").asText();
 }
 Map<String,Object> body(String day,String category){return Map.of("visitDayId",day,"lines",List.of(Map.of("categoryId",category,"quantity",1)));}
 String book(Account visitor,String day,String category){return create("/bookings",body(day,category),visitor).get("id").asText();}
 @Test void concurrentReservationsCannotExceedPersonCapacity() {
  var admin=account(true);String day=day(admin,1,false),category=category(admin);var first=account(false);var second=account(false);
  var one=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/bookings",body(day,category),first));var two=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/bookings",body(day,category),second));
  assertThat(List.of(one.join().getStatusCode().value(),two.join().getStatusCode().value()).stream().sorted().toList()).containsExactly(201,409);
  assertThat(jdbc.queryForObject("SELECT reserved_count FROM zoo_visit_days WHERE id=?",Integer.class,day)).isEqualTo(1);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking_tickets t JOIN ticket_bookings b ON b.id=t.booking_id WHERE b.visit_day_id=?",Integer.class,day)).isEqualTo(1);
 }
 @Test void identicalBookingReplayDoesNotReserveTwiceAndDateRulesAreEnforced() {
  var admin=account(true);var visitor=account(false);String day=day(admin,1,false),category=category(admin),key=UUID.randomUUID().toString();var headers=new HttpHeaders();headers.setBearerAuth(visitor.token());headers.setContentType(MediaType.APPLICATION_JSON);headers.set("Idempotency-Key",key);
  var first=http.exchange("/api/v1/bookings",HttpMethod.POST,new HttpEntity<>(body(day,category),headers),com.fasterxml.jackson.databind.JsonNode.class);assertThat(first.getStatusCode().value()).isEqualTo(201);String booking=first.getBody().get("id").asText();var replay=http.exchange("/api/v1/bookings",HttpMethod.POST,new HttpEntity<>(body(day,category),headers),com.fasterxml.jackson.databind.JsonNode.class);assertThat(replay.getBody().get("id").asText()).isEqualTo(booking);assertThat(jdbc.queryForObject("SELECT reserved_count FROM zoo_visit_days WHERE id=?",Integer.class,day)).isEqualTo(1);
  String ticket=jdbc.queryForObject("SELECT id FROM booking_tickets WHERE booking_id=?",String.class,booking);String token=call(HttpMethod.GET,"/tickets/"+ticket+"/payload",null,visitor).getBody().get("payload").asText();create("/bookings/"+booking+"/payments",Map.of("entryType","COLLECTION","amount",120.50),admin);var wrongDay=call(HttpMethod.POST,"/tickets/verify",Map.of("token",token),admin);assertThat(wrongDay.getStatusCode().value()).isEqualTo(409);assertThat(wrongDay.getBody().get("reasonCode").asText()).isEqualTo("WRONG_VISIT_DATE");
  jdbc.update("UPDATE zoo_visit_days SET cancellation_cutoff_at=TIMESTAMPADD(SECOND,-5,UTC_TIMESTAMP(6)) WHERE id=?",day);assertThat(call(HttpMethod.POST,"/bookings/"+booking+"/cancel",null,visitor).getStatusCode().value()).isEqualTo(409);
 }
 @Test void bookingPricingOwnershipCancellationAndActualRefundAreEnforced() {
  var admin=account(true);var visitor=account(false);var other=account(false);String day=day(admin,2,false),category=category(admin),booking=book(visitor,day,category);
  var view=call(HttpMethod.GET,"/bookings/"+booking,null,visitor).getBody();assertThat(view.get("paymentStatus").asText()).isEqualTo("PENDING");assertThat(view.get("totalAmount").decimalValue()).isEqualByComparingTo("120.50");String ticket=view.at("/tickets/0/id").asText();
  assertThat(call(HttpMethod.GET,"/bookings/"+booking,null,other).getStatusCode().value()).isEqualTo(403);assertThat(call(HttpMethod.GET,"/tickets/"+ticket+"/payload",null,other).getStatusCode().value()).isEqualTo(403);
  var injected=new HashMap<String,Object>(body(day,category));injected.put("totalAmount",0);assertThat(call(HttpMethod.POST,"/bookings",injected,visitor).getStatusCode().value()).isEqualTo(400);
  String collection=create("/bookings/"+booking+"/payments",Map.of("entryType","COLLECTION","amount",120.50,"externalReference","Fixture cash collection"),admin).get("id").asText();
  assertThat(call(HttpMethod.GET,"/bookings/"+booking,null,visitor).getBody().get("paymentStatus").asText()).isEqualTo("PAID");
  assertThat(call(HttpMethod.POST,"/bookings/"+booking+"/cancel",null,visitor).getStatusCode().value()).isEqualTo(200);call(HttpMethod.POST,"/bookings/"+booking+"/cancel",null,visitor);
  assertThat(jdbc.queryForObject("SELECT reserved_count FROM zoo_visit_days WHERE id=?",Integer.class,day)).isZero();assertThat(jdbc.queryForObject("SELECT payment_status FROM ticket_bookings WHERE id=?",String.class,booking)).isEqualTo("REFUND_PENDING");
  create("/bookings/"+booking+"/payments",Map.of("entryType","REFUND","amount",120.50,"collectionId",collection,"externalReference","Fixture actual cash refund"),admin);
  assertThat(jdbc.queryForObject("SELECT payment_status FROM ticket_bookings WHERE id=?",String.class,booking)).isEqualTo("REFUNDED");
  assertThat(call(HttpMethod.POST,"/bookings/"+booking+"/payments",Map.of("entryType","REFUND","amount",1,"collectionId",collection),admin).getStatusCode().value()).isEqualTo(409);
 }
 @Test void signedQrRejectsTamperingPendingPaymentAndDuplicateConcurrentEntry() {
  var admin=account(true);var visitor=account(false);String day=day(admin,1000000,true),category=category(admin),booking=book(visitor,day,category);String ticket=jdbc.queryForObject("SELECT id FROM booking_tickets WHERE booking_id=?",String.class,booking);
  String token=call(HttpMethod.GET,"/tickets/"+ticket+"/payload",null,visitor).getBody().get("payload").asText();
  assertThat(call(HttpMethod.POST,"/tickets/verify",Map.of("token",token+"x"),admin).getStatusCode().value()).isEqualTo(400);
  var pending=call(HttpMethod.POST,"/tickets/verify",Map.of("token",token),admin);assertThat(pending.getStatusCode().value()).isEqualTo(409);assertThat(pending.getBody().get("reasonCode").asText()).isEqualTo("PAYMENT_PENDING");
  create("/bookings/"+booking+"/payments",Map.of("entryType","COLLECTION","amount",120.50),admin);
  var first=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/tickets/verify",Map.of("token",token),admin));var second=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/tickets/verify",Map.of("token",token),admin));assertThat(List.of(first.join().getStatusCode().value(),second.join().getStatusCode().value()).stream().sorted().toList()).containsExactly(200,409);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ticket_verifications WHERE ticket_id=? AND result='ACCEPTED'",Integer.class,ticket)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT status FROM booking_tickets WHERE id=?",String.class,ticket)).isEqualTo("USED");
  assertThat(call(HttpMethod.POST,"/bookings/"+booking+"/cancel",null,visitor).getStatusCode().value()).isEqualTo(409);
 }
 @Test void eventCapacityAndRegistrationHistoryStayConsistent() {
  var admin=account(true);var visitor=account(false);var other=account(false);String location=location(admin);String event=create("/events",Map.of("title","Fixture event","description","Human-hosted event fixture","locationId",location,"startsAt",Instant.now().plusSeconds(7200).toString(),"endsAt",Instant.now().plusSeconds(10800).toString(),"registrationClosesAt",Instant.now().plusSeconds(3600).toString(),"capacity",1,"status","PUBLISHED"),admin).get("id").asText();
  var first=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/events/"+event+"/registrations",Map.of("quantity",1),visitor));var second=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/events/"+event+"/registrations",Map.of("quantity",1),other));assertThat(List.of(first.join().getStatusCode().value(),second.join().getStatusCode().value()).stream().sorted().toList()).containsExactly(201,409);
  String owner=jdbc.queryForObject("SELECT visitor_id FROM event_registrations WHERE event_id=? AND status='ACTIVE'",String.class,event);Account winner=owner.equals(visitor.id())?visitor:other;
  assertThat(call(HttpMethod.POST,"/events/"+event+"/registration/cancel",null,winner).getStatusCode().value()).isEqualTo(200);assertThat(jdbc.queryForObject("SELECT registered_count FROM zoo_events WHERE id=?",Integer.class,event)).isZero();create("/events/"+event+"/registrations",Map.of("quantity",1),winner);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM event_registrations WHERE event_id=?",Integer.class,event)).isEqualTo(1);
 }
}
