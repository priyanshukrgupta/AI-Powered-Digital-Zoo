package com.digitalzoo.integration;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class ZooCatalogIT extends IntegrationSupport {
    @Test void publicViewsHideCareDetailsAndVisitorsCannotModifyAnimals() {
        var admin=account(true);String species=species(admin),animal=animal(admin,species);var visitor=account(false);
        var publicView=call(HttpMethod.GET,"/animals/"+animal,null,null);
        assertThat(publicView.getStatusCode().value()).isEqualTo(200);
        assertThat(publicView.getBody().has("healthStatus")).isFalse();assertThat(publicView.getBody().has("operationalDescription")).isFalse();
        assertThat(call(HttpMethod.GET,"/animals/"+animal+"/operations",null,visitor).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.DELETE,"/animals/"+animal,null,visitor).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.GET,"/animals?sort=untrusted",null,null).getStatusCode().value()).isEqualTo(400);
    }
    @Test void capacityIsSerializedAndArchivePreservesHistory() {
        var admin=account(true);String species=species(admin),first=animal(admin,species),second=animal(admin,species),habitat=enclosure(admin,species,1);
        var body=Map.of("enclosureId",habitat,"reason","Authorized fixture placement");
        var a=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/animals/"+first+"/movements",body,admin));
        var b=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/animals/"+second+"/movements",body,admin));
        var results=List.of(a.join(),b.join());assertThat(results.stream().map(r->r.getStatusCode().value()).sorted().toList()).containsExactly(200,409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animal_enclosure_history WHERE enclosure_id=? AND exited_at IS NULL",Integer.class,habitat)).isEqualTo(1);
        String placed=jdbc.queryForObject("SELECT animal_id FROM animal_enclosure_history WHERE enclosure_id=? AND exited_at IS NULL",String.class,habitat);
        assertThat(call(HttpMethod.DELETE,"/animals/"+placed,null,admin).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.GET,"/animals/"+placed,null,null).getStatusCode().value()).isEqualTo(404);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animal_enclosure_history WHERE animal_id=? AND exited_at IS NOT NULL",Integer.class,placed)).isEqualTo(1);
    }
    @Test void incompatibleSpeciesAndStaleWritesAreRejected() {
        var admin=account(true);String one=species(admin),two=species(admin),animal=animal(admin,one),habitat=enclosure(admin,two,2);
        assertThat(call(HttpMethod.POST,"/animals/"+animal+"/movements",Map.of("enclosureId",habitat,"reason","Invalid species"),admin).getStatusCode().value()).isEqualTo(409);
        assertThat(call(HttpMethod.PUT,"/animals/"+animal,Map.of("animalCode",code(),"name","Stale update","speciesId",one,"gender","UNKNOWN","registrationDate","2026-01-01","healthStatus","HEALTHY","version",999),admin).getStatusCode().value()).isEqualTo(409);
    }
}
