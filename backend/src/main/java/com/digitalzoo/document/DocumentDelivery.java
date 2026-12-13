package com.digitalzoo.document;

import com.digitalzoo.common.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.MongoWriteException;
import com.mongodb.client.model.ReplaceOptions;
import java.time.Instant;
import java.util.*;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** SQL delivery buffer and revision ledger; Mongo owns the published document. No distributed transaction. */
@Service
public class DocumentDelivery {
    private final JdbcTemplate sql;private final MongoTemplate mongo;private final ObjectMapper json;private final TransactionTemplate tx;private final boolean enabled;
    public DocumentDelivery(JdbcTemplate sql,MongoTemplate mongo,ObjectMapper json,PlatformTransactionManager manager,@Value("${app.documents.worker-enabled:true}") boolean enabled) { this.sql=sql;this.mongo=mongo;this.json=json;this.tx=new TransactionTemplate(manager);this.enabled=enabled; }
    public Map<String,Object> state(String id,String type) { return sql.query("SELECT source_revision AS sourceRevision,applied_revision AS appliedRevision,status FROM document_sync_states WHERE aggregate_id=? AND document_type=?",SqlPage.row(),id,type).stream().findFirst().orElse(Map.of("sourceRevision",0L,"appliedRevision",0L,"status","NOT_CREATED")); }
    /** Must join the caller's SQL transaction. Lock order: animal, then document state. */
    public long enqueue(String id,String type,Map<String,Object> payload,Long expected) {
        if(!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("Document events require a SQL transaction");
        sql.update("INSERT IGNORE INTO document_sync_states(aggregate_id,document_type,updated_at) VALUES(?,?,UTC_TIMESTAMP(6))",id,type);
        long current=sql.queryForObject("SELECT source_revision FROM document_sync_states WHERE aggregate_id=? AND document_type=? FOR UPDATE",Long.class,id,type);
        if(expected!=null&&current!=expected) throw ApiException.conflict("Content changed; reload before saving");long next=current+1;
        try { sql.update("INSERT INTO outbox_events(id,aggregate_id,document_type,source_revision,payload,next_attempt_at,created_at) VALUES(?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",UUID.randomUUID().toString(),id,type,next,json.writeValueAsString(payload)); }
        catch(com.fasterxml.jackson.core.JsonProcessingException exception) { throw new IllegalArgumentException("Invalid document payload"); }
        sql.update("UPDATE document_sync_states SET source_revision=?,status='PENDING',updated_at=UTC_TIMESTAMP(6) WHERE aggregate_id=? AND document_type=?",next,id,type);return next;
    }
    public long enqueueRequest(String id,String type,Map<String,Object> payload,long expected,String key) {
        if(key==null||key.isBlank()||key.length()>120) throw new ApiException(400,"IDEMPOTENCY_KEY_REQUIRED","Provide a bounded Idempotency-Key");
        byte[] hash;
        try { hash=com.digitalzoo.auth.SessionStore.hash(json.writeValueAsString(new TreeMap<>(payload))); } catch(Exception invalid) { throw new IllegalArgumentException("Invalid content"); }
        var existing=sql.queryForList("SELECT source_revision,request_hash FROM outbox_events WHERE aggregate_id=? AND document_type=? AND operation_key=?",id,type,key);
        if(!existing.isEmpty()) { if(!java.security.MessageDigest.isEqual(hash,(byte[])existing.getFirst().get("request_hash"))) throw ApiException.conflict("This operation key was used for different content");return ((Number)existing.getFirst().get("source_revision")).longValue(); }
        long revision=enqueue(id,type,payload,expected);sql.update("UPDATE outbox_events SET operation_key=?,request_hash=? WHERE aggregate_id=? AND document_type=? AND source_revision=?",key,hash,id,type,revision);return revision;
    }
    public void archiveAnimal(String animal) {
        enqueue(animal,"EDUCATION",Map.of("animalId",animal,"lifecycle","ARCHIVED"),null);
        for(String image:sql.queryForList("SELECT id FROM uploaded_files WHERE animal_id=? AND kind='IMAGE'",String.class,animal)) enqueue(image,"MEDIA",Map.of("animalId",animal,"lifecycle","ARCHIVED"),null);
        for(String video:sql.queryForList("SELECT id FROM animal_videos WHERE animal_id=?",String.class,animal)) enqueue(video,"MEDIA",Map.of("animalId",animal,"lifecycle","ARCHIVED"),null);
    }
    @Scheduled(fixedDelayString="${app.documents.poll-ms:5000}") public void tick() { if(enabled) deliverPending(); }
    public void deliverPending() {
        for(int i=0;i<20;i++) {
            String owner=UUID.randomUUID().toString();
            Map<String,Object> event=tx.execute(status->{
                var rows=sql.query("SELECT e.id,e.aggregate_id,e.document_type,e.source_revision,e.payload,e.attempts FROM outbox_events e WHERE e.superseded_by IS NULL AND ((e.status='PENDING' AND e.next_attempt_at<=UTC_TIMESTAMP(6)) OR (e.status='PROCESSING' AND e.lease_until<UTC_TIMESTAMP(6))) AND NOT EXISTS(SELECT 1 FROM outbox_events earlier WHERE earlier.aggregate_id=e.aggregate_id AND earlier.document_type=e.document_type AND earlier.source_revision<e.source_revision AND earlier.status<>'DELIVERED' AND earlier.superseded_by IS NULL) ORDER BY e.created_at,e.id LIMIT 1 FOR UPDATE SKIP LOCKED",SqlPage.row());
                if(rows.isEmpty()) return null;var row=rows.getFirst();
                sql.update("UPDATE outbox_events SET status='PROCESSING',attempts=attempts+1,lease_owner=?,lease_until=TIMESTAMPADD(SECOND,30,UTC_TIMESTAMP(6)) WHERE id=?",owner,row.get("id"));return row;
            });
            if(event==null) return;
            String id=event.get("aggregate_id").toString(),type=event.get("document_type").toString();long revision=((Number)event.get("source_revision")).longValue();
            try {
                String collection=switch(type) { case "EDUCATION"->"animal_educational_content";case "MEDIA"->"animal_media_metadata";default->throw new IllegalArgumentException("Unsupported document type"); };
                var documents=mongo.getCollection(collection);var existing=documents.find(new Document("_id",id)).first();
                if(existing==null||((Number)existing.get("sourceRevision")).longValue()<revision) {
                    Document payload=Document.parse(event.get("payload").toString());Date now=Date.from(Instant.now());
                    payload.put("_id",id);payload.put("schemaVersion",1);payload.put("sourceRevision",revision);payload.put("isDemo",Boolean.TRUE.equals(sql.queryForObject("SELECT is_demo FROM animals WHERE id=?",Boolean.class,payload.get("animalId"))));
                    payload.put("createdAt",existing==null?now:existing.getDate("createdAt"));payload.put("updatedAt",now);
                    try { documents.replaceOne(new Document("_id",id).append("sourceRevision",new Document("$lt",revision)),payload,new ReplaceOptions().upsert(true)); }
                    catch(MongoWriteException collision) { if(collision.getError().getCode()!=11000) throw collision;var latest=documents.find(new Document("_id",id)).first();if(latest==null||((Number)latest.get("sourceRevision")).longValue()<revision) throw collision; }
                }
                tx.executeWithoutResult(status->{
                    int changed=sql.update("UPDATE outbox_events SET status='DELIVERED',completed_at=UTC_TIMESTAMP(6),lease_until=NULL,lease_owner=NULL,last_error_code=NULL WHERE id=? AND lease_owner=?",event.get("id"),owner);
                    if(changed==1) sql.update("UPDATE document_sync_states SET applied_revision=GREATEST(applied_revision,?),status=CASE WHEN source_revision<=? THEN 'SYNCED' ELSE 'PENDING' END,updated_at=UTC_TIMESTAMP(6) WHERE aggregate_id=? AND document_type=?",revision,revision,id,type);
                });
            } catch(RuntimeException failure) {
                int attempts=((Number)event.get("attempts")).intValue()+1;boolean permanent=failure instanceof MongoWriteException write&&(write.getError().getCode()==121||write.getError().getCode()==13);boolean terminal=permanent||attempts>=8;
                tx.executeWithoutResult(status->{
                    sql.update("UPDATE outbox_events SET status=?,next_attempt_at=TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(6)),lease_until=NULL,lease_owner=NULL,last_error_code=? WHERE id=? AND lease_owner=?",terminal?"FAILED":"PENDING",Math.min(900,5*(1<<attempts))+java.util.concurrent.ThreadLocalRandom.current().nextInt(5),permanent?"DOCUMENT_REJECTED":"DOCUMENT_DELIVERY_FAILED",event.get("id"),owner);
                    if(terminal) sql.update("UPDATE document_sync_states SET status='FAILED' WHERE aggregate_id=? AND document_type=? AND source_revision=?",id,type,revision);
                });
            }
        }
    }
    @Scheduled(fixedDelay=3600000) public void expireCompletedBuffers() { if(enabled) sql.update("UPDATE outbox_events SET payload=JSON_OBJECT() WHERE ((status='DELIVERED' AND completed_at<TIMESTAMPADD(DAY,-7,UTC_TIMESTAMP(6))) OR superseded_at<TIMESTAMPADD(DAY,-7,UTC_TIMESTAMP(6))) AND JSON_LENGTH(payload)>0"); }
}
