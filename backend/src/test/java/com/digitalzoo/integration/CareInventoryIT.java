package com.digitalzoo.integration;

import com.digitalzoo.feeding.FeedingService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class CareInventoryIT extends IntegrationSupport {
 @Autowired FeedingService feeding;
 String item(Account admin,String kind) { return create("/inventory/items",Map.of("code",code(),"name","Fixture stock "+code(),"kind",kind,"unit","kg","minimumQuantity",2,"active",true),admin).get("id").asText(); }
 String receive(Account admin,String item,int quantity) { create("/inventory/receipts",Map.of("itemId",item,"batchNumber",code(),"expiryDate","2099-12-31","supplierName","Fixture supplier","quantity",quantity,"reason","Fixture receipt"),admin);return jdbc.queryForObject("SELECT id FROM inventory_batches WHERE item_id=? ORDER BY received_at DESC,id DESC LIMIT 1",String.class,item); }
 @Test void receiptReplayHasOneJournalEntryAndDifferentBodyIsRejected() {
  var admin=account(true);String item=item(admin,"MEDICINE"),key=UUID.randomUUID().toString();var body=Map.of("itemId",item,"batchNumber",code(),"expiryDate","2099-12-31","supplierName","Fixture supplier","quantity",5,"reason","Fixture receipt");var headers=new HttpHeaders();headers.setBearerAuth(admin.token());headers.setContentType(MediaType.APPLICATION_JSON);headers.set("Idempotency-Key",key);
  for(int i=0;i<2;i++) assertThat(http.exchange("/api/v1/inventory/receipts",HttpMethod.POST,new HttpEntity<>(body,headers),String.class).getStatusCode().value()).isEqualTo(201);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM inventory_stock_transactions WHERE operation_key=?",Integer.class,key)).isEqualTo(1);
  var changed=new HashMap<String,Object>(body);changed.put("quantity",6);assertThat(http.exchange("/api/v1/inventory/receipts",HttpMethod.POST,new HttpEntity<>(changed,headers),String.class).getStatusCode().value()).isEqualTo(409);
 }
 @Test void clinicalUploadsArePrivateAndExpiredStockCannotBeDispensed() throws Exception {
  var admin=account(true);String animal=animal(admin,species(admin));String record=create("/health/records",Map.of("animalId",animal,"recordType","EXAM","observedAt",Instant.now().minusSeconds(2).toString(),"observation","Fixture exam","healthStatus","HEALTHY"),admin).get("id").asText();
  var bytes=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",bytes);
  var body=new org.springframework.util.LinkedMultiValueMap<String,Object>();body.add("file",new org.springframework.core.io.ByteArrayResource(bytes.toByteArray()){@Override public String getFilename(){return "scan.png";}});body.add("description","Private fixture scan");var headers=new HttpHeaders();headers.setBearerAuth(admin.token());headers.setContentType(MediaType.MULTIPART_FORM_DATA);
  var upload=http.exchange("/api/v1/health/records/"+record+"/attachments",HttpMethod.POST,new HttpEntity<>(body,headers),com.fasterxml.jackson.databind.JsonNode.class);assertThat(upload.getStatusCode().value()).isEqualTo(201);String file=upload.getBody().get("id").asText();
  assertThat(http.getForEntity("/api/v1/files/"+file,String.class).getStatusCode().value()).isEqualTo(404);assertThat(call(HttpMethod.GET,"/health/files/"+file,null,account(false)).getStatusCode().value()).isEqualTo(403);
  var downloadHeaders=new HttpHeaders();downloadHeaders.setBearerAuth(admin.token());var download=http.exchange("/api/v1/health/files/"+file,HttpMethod.GET,new HttpEntity<>(downloadHeaders),byte[].class);assertThat(download.getStatusCode().value()).isEqualTo(200);assertThat(download.getHeaders().getCacheControl()).contains("no-store");
  String food=item(admin,"FOOD"),batch=receive(admin,food,10);jdbc.update("UPDATE inventory_batches SET expiry_date='2000-01-01' WHERE id=?",batch);
  var stock=new org.springframework.transaction.support.TransactionTemplate(transactionManager);assertThatThrownBy(()->stock.executeWithoutResult(status->inventory.consume(food,BigDecimal.ONE,"FEEDING",UUID.randomUUID().toString(),admin.id()))).isInstanceOf(com.digitalzoo.common.ApiException.class);
  assertThat(jdbc.queryForObject("SELECT available_quantity FROM inventory_batches WHERE id=?",BigDecimal.class,batch)).isEqualByComparingTo("10");
 }
 @Autowired com.digitalzoo.inventory.InventoryService inventory;@Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
 @Test void competingStockDeductionsCannotGoNegativeAndLedgerReconciles() {
  var admin=account(true);String item=item(admin,"SUPPLY"),batch=receive(admin,item,10);var deduction=Map.of("type","ADJUST_OUT","quantity",6,"reason","Actual fixture usage");
  var first=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/inventory/batches/"+batch+"/adjustments",deduction,admin));var second=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/inventory/batches/"+batch+"/adjustments",deduction,admin));
  assertThat(List.of(first.join().getStatusCode().value(),second.join().getStatusCode().value()).stream().sorted().toList()).containsExactly(200,409);
  assertThat(jdbc.queryForObject("SELECT available_quantity FROM inventory_batches WHERE id=?",BigDecimal.class,batch)).isEqualByComparingTo("4");
  assertThat(jdbc.queryForObject("SELECT SUM(quantity_delta) FROM inventory_stock_transactions WHERE batch_id=?",BigDecimal.class,batch)).isEqualByComparingTo("4");
  assertThat(call(HttpMethod.GET,"/inventory/items",null,account(false)).getStatusCode().value()).isEqualTo(403);
 }
 @Test void clinicalRecordsUpdateAnimalStateAndRejectCrossAnimalTreatments() {
  var admin=account(true);String species=species(admin),animal=animal(admin,species),other=animal(admin,species);var vet=staff("VETERINARIAN","health.read","health.write");
  String record=create("/health/records",Map.of("animalId",animal,"recordType","DIAGNOSIS","observedAt",Instant.now().minusSeconds(5).toString(),"observation","Fixture examination","symptoms","Fixture symptoms","diagnosis","Fixture diagnosis","healthStatus","UNDER_OBSERVATION"),admin).get("id").asText();
  assertThat(jdbc.queryForObject("SELECT health_status FROM animals WHERE id=?",String.class,animal)).isEqualTo("UNDER_OBSERVATION");
  assertThat(call(HttpMethod.GET,"/health/records/"+record,null,vet.account()).getStatusCode().value()).isEqualTo(403);
  assertThat(call(HttpMethod.POST,"/health/treatments",Map.of("animalId",other,"healthRecordId",record,"veterinarianId",vet.profileId(),"diagnosis","Fixture diagnosis","treatmentPlan","Fixture plan","startsOn",LocalDate.now(ZoneOffset.UTC).toString()),admin).getStatusCode().value()).isEqualTo(400);
 }
 @Test void medicationAllocationUsesUnexpiredBatchesAndDuplicateDoseIsRejected() {
  var admin=account(true);String animal=animal(admin,species(admin)),medicine=item(admin,"MEDICINE");receive(admin,medicine,2);receive(admin,medicine,3);var vet=staff("VETERINARIAN","medication.administer");
  String record=create("/health/records",Map.of("animalId",animal,"recordType","EXAM","observedAt",Instant.now().minusSeconds(2).toString(),"observation","Fixture exam","healthStatus","ILL"),admin).get("id").asText();
  String treatment=create("/health/treatments",Map.of("animalId",animal,"healthRecordId",record,"veterinarianId",vet.profileId(),"diagnosis","Fixture condition","treatmentPlan","Fixture treatment","startsOn",LocalDate.now(ZoneOffset.UTC).toString()),admin).get("id").asText();
  String prescription=create("/health/treatments/"+treatment+"/prescriptions",Map.of("medicationId",medicine,"doseQuantity",4,"route","ORAL","frequencyNotes","One scheduled fixture dose","doses",List.of(Map.of("dueAt",Instant.now().minusSeconds(5).toString(),"assignedStaffId",vet.profileId()))),admin).get("id").asText();
  String dose=jdbc.queryForObject("SELECT id FROM treatment_schedules WHERE prescription_id=?",String.class,prescription);
  var response=call(HttpMethod.POST,"/health/doses/"+dose+"/administer",Map.of("notes","Actual fixture administration"),admin);assertThat(response.getStatusCode().value()).isEqualTo(200);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM treatment_administration_stock WHERE administration_id=?",Integer.class,response.getBody().get("id").asText())).isEqualTo(2);
  assertThat(jdbc.queryForObject("SELECT SUM(available_quantity) FROM inventory_batches WHERE item_id=?",BigDecimal.class,medicine)).isEqualByComparingTo("1");
  assertThat(call(HttpMethod.POST,"/health/doses/"+dose+"/administer",Map.of(),admin).getStatusCode().value()).isEqualTo(409);
 }
 @Test void feedingShortageRollsBackAndConcurrentCompletionIsSingleUse() {
  var admin=account(true);String animal=animal(admin,species(admin)),food=item(admin,"FOOD");var keeper=staff("ANIMAL_KEEPER","feeding.complete");
  create("/staff/assignments",Map.of("staffId",keeper.profileId(),"animalId",animal,"assignmentType","KEEPER","primary",true),admin);
  String schedule=create("/feeding/schedules",Map.of("animalId",animal,"assignedStaffId",keeper.profileId(),"foodItemId",food,"quantity",3,"localTime",LocalTime.now(ZoneOffset.UTC).minusMinutes(10).withNano(0).toString(),"recurrence","DAILY","startsOn",LocalDate.now(ZoneOffset.UTC).toString(),"timezone","UTC","weekdays",List.of()),admin).get("id").asText();
  String task=jdbc.queryForObject("SELECT id FROM feeding_occurrences WHERE schedule_id=? AND due_at<=UTC_TIMESTAMP(6) ORDER BY due_at DESC LIMIT 1",String.class,schedule);var completion=Map.of("actualQuantity",3,"observation","Actual fixture feeding");
  assertThat(call(HttpMethod.POST,"/feeding/tasks/"+task+"/complete",completion,keeper.account()).getStatusCode().value()).isEqualTo(409);
  assertThat(jdbc.queryForObject("SELECT status FROM feeding_occurrences WHERE id=?",String.class,task)).isEqualTo("PENDING");receive(admin,food,10);
  var first=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/feeding/tasks/"+task+"/complete",completion,keeper.account()));var second=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/feeding/tasks/"+task+"/complete",completion,keeper.account()));
  assertThat(List.of(first.join().getStatusCode().value(),second.join().getStatusCode().value()).stream().sorted().toList()).containsExactly(200,409);
  assertThat(jdbc.queryForObject("SELECT SUM(available_quantity) FROM inventory_batches WHERE item_id=?",BigDecimal.class,food)).isEqualByComparingTo("7");feeding.refreshTasks();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM feeding_logs WHERE occurrence_id=?",Integer.class,task)).isEqualTo(1);
 }
}
