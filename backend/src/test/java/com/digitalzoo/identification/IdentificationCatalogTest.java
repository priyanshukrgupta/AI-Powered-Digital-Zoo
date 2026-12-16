package com.digitalzoo.identification;

import com.mongodb.MongoException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class IdentificationCatalogTest {
    @Test void unavailableMongoKeepsPublicSqlMatches() {
        var mongo=mock(MongoTemplate.class);
        var catalog=spy(new IdentificationCatalog(mock(JdbcTemplate.class),mongo));
        doReturn(List.of(new IdentificationCatalog.Species("s","Lion","Panthera leo"))).when(catalog).species("lion");
        doReturn(List.of(new IdentificationCatalog.Animal("a","Listed lion","Lion","Panthera leo"))).when(catalog).animals("lion");
        when(mongo.getCollection("animal_educational_content")).thenThrow(new MongoException("Controlled unavailable store"));
        var result=catalog.lookup("lion");
        assertThat(result.status()).isEqualTo("AVAILABLE");assertThat(result.animals()).hasSize(1);
        assertThat(result.educationStatus()).isEqualTo("UNAVAILABLE");assertThat(result.education()).isEmpty();
    }
    @Test void emptyCatalogueAndFailedSqlAreDifferentAndDoNotReadMongo() {
        var mongo=mock(MongoTemplate.class);
        var catalog=spy(new IdentificationCatalog(mock(JdbcTemplate.class),mongo));
        doReturn(List.of()).when(catalog).species("tiger");doReturn(List.of()).when(catalog).animals("tiger");
        assertThat(catalog.lookup("tiger").status()).isEqualTo("NO_MATCHES");
        doThrow(new DataAccessResourceFailureException("Controlled unavailable store")).when(catalog).species("tiger");
        assertThat(catalog.lookup("tiger").status()).isEqualTo("UNAVAILABLE");verifyNoInteractions(mongo);
    }
}
