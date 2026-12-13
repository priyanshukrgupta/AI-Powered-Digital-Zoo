package com.digitalzoo.integration;
import com.digitalzoo.common.BusinessClock;
import com.digitalzoo.inventory.InventoryService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class InventoryExpiryIT extends IntegrationSupport {
 @MockitoSpyBean BusinessClock clock;@Autowired InventoryService stock;@Autowired PlatformTransactionManager manager;
 @Test void expiryUsesTheSameZooCalendarForReceiptDisplayAndConsumption(){var admin=account(true);doReturn(LocalDate.of(2026,11,7)).when(clock).date();String item=create("/inventory/items",Map.of("code",code(),"name","Calendar fixture medicine","kind","MEDICINE","unit","ml","minimumQuantity",1,"active",true),admin).get("id").asText();var receipt=new HashMap<String,Object>();receipt.put("itemId",item);receipt.put("batchNumber",code());receipt.put("expiryDate","2026-11-06");receipt.put("supplierName","Fixture supplier");receipt.put("quantity",10);receipt.put("reason","Calendar fixture receipt");assertThat(call(HttpMethod.POST,"/inventory/receipts",receipt,admin).getStatusCode().value()).isEqualTo(400);receipt.put("expiryDate","2026-11-07");create("/inventory/receipts",receipt,admin);assertThat(call(HttpMethod.GET,"/inventory/items/"+item,null,admin).getBody().get("availableQuantity").decimalValue()).isEqualByComparingTo("10");doReturn(LocalDate.of(2026,11,8)).when(clock).date();assertThat(call(HttpMethod.GET,"/inventory/items/"+item,null,admin).getBody().get("availableQuantity").decimalValue()).isEqualByComparingTo("0");assertThatThrownBy(()->new TransactionTemplate(manager).executeWithoutResult(status->stock.consume(item,BigDecimal.ONE,"DISPENSE",UUID.randomUUID().toString(),admin.id()))).isInstanceOf(com.digitalzoo.common.ApiException.class);assertThat(jdbc.queryForObject("SELECT SUM(available_quantity) FROM inventory_batches WHERE item_id=?",BigDecimal.class,item)).isEqualByComparingTo("10");}
}
