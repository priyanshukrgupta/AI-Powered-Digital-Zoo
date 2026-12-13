package com.digitalzoo.integration;
import com.digitalzoo.notification.NotificationDelivery;
import java.lang.reflect.Type;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.test.context.*;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class NotificationsIT extends IntegrationSupport {
 @LocalServerPort int port;@Autowired NotificationDelivery delivery;@Autowired SimpUserRegistry registry;
 Map<String,Object> notification(String audience,String type,Collection<String> recipients){return Map.of("title","Fixture announcement","body","An actual persisted test announcement","type",type,"severity",type.equals("EMERGENCY")?"CRITICAL":"INFO","audience",audience,"status","PUBLISHED","recipientIds",recipients);}
 @Test void privateReadScopeAndEmergencyAuthorityAreEnforced() {
  var admin=account(true);var visitor=account(false);var other=account(false);String id=create("/operations/notifications",notification("TARGETED","GENERAL",List.of(visitor.id())),admin).get("id").asText();
  assertThat(call(HttpMethod.GET,"/notifications/"+id,null,visitor).getStatusCode().value()).isEqualTo(200);assertThat(call(HttpMethod.GET,"/notifications/"+id,null,other).getStatusCode().value()).isEqualTo(404);
  assertThat(call(HttpMethod.GET,"/notifications",null,visitor).getStatusCode().value()).isEqualTo(200);assertThat(call(HttpMethod.POST,"/notifications/"+id+"/read",null,visitor).getStatusCode().value()).isEqualTo(200);assertThat(jdbc.queryForObject("SELECT read_at IS NOT NULL FROM notification_recipients WHERE notification_id=? AND user_id=?",Boolean.class,id,visitor.id())).isTrue();
  var announcer=staff("VISITOR_GUIDE","announcement.publish");assertThat(call(HttpMethod.POST,"/operations/notifications",notification("PUBLIC","EMERGENCY",List.of()),announcer.account()).getStatusCode().value()).isEqualTo(403);
  String alert=create("/operations/notifications",notification("PUBLIC","EMERGENCY",List.of()),admin).get("id").asText();assertThat(call(HttpMethod.POST,"/operations/notifications/"+alert+"/resolve",Map.of("note","Fixture incident resolved","version",1),admin).getStatusCode().value()).isEqualTo(200);assertThat(jdbc.queryForObject("SELECT resolved_at IS NOT NULL FROM notifications WHERE id=?",Boolean.class,alert)).isTrue();
 }
 WebSocketStompClient client(){var client=new WebSocketStompClient(new StandardWebSocketClient());client.setMessageConverter(new MappingJackson2MessageConverter());return client;}
 void disconnectRejectedSession(StompSession session){
  if(session==null||!session.isConnected())return;
  try{session.disconnect();}catch(org.springframework.messaging.MessageDeliveryException closed){
   // A server security rejection can close the socket between isConnected and DISCONNECT.
   if(!(closed.getCause() instanceof IllegalStateException cause)||!cause.getMessage().contains("WebSocket session has been closed"))throw closed;
  }
 }
 @Test void stompRequiresCredentialsAndRejectsClientPublication()throws Exception{
  var actor=account(false);var client=client();var error=new CompletableFuture<String>();StompSession session=null;
  try{var webHeaders=new WebSocketHttpHeaders();webHeaders.setOrigin("http://127.0.0.1:5173");assertThatThrownBy(()->client.connectAsync("ws://127.0.0.1:"+port+"/ws",webHeaders,new StompHeaders(),new StompSessionHandlerAdapter(){}).get(10,TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
   session=connect(client,actor,error);Long before=jdbc.queryForObject("SELECT COUNT(*) FROM notifications",Long.class);session.send("/app/emergencies",Map.of("type","EMERGENCY","body","Forbidden fixture publication"));assertThat(error.get(10,TimeUnit.SECONDS)).isIn("ERROR","CLOSED");assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications",Long.class)).isEqualTo(before);
  }finally{disconnectRejectedSession(session);client.stop();}
 }
 StompSession connect(WebSocketStompClient client,Account actor,CompletableFuture<String> error)throws Exception{var headers=new WebSocketHttpHeaders();headers.setOrigin("http://127.0.0.1:5173");var connect=new StompHeaders();connect.set("Authorization","Bearer "+actor.token());return client.connectAsync("ws://127.0.0.1:"+port+"/ws",headers,connect,new StompSessionHandlerAdapter(){@Override public Type getPayloadType(StompHeaders h){return byte[].class;}@Override public void handleFrame(StompHeaders h,Object body){error.complete("ERROR");}@Override public void handleTransportError(StompSession session,Throwable failure){error.complete("CLOSED");}}).get(10,TimeUnit.SECONDS);}
 @Test void authenticatedPersonalStompDeliveryRecoversFromRestAndRejectsOtherDestinations()throws Exception {
  var admin=account(true);var visitor=account(false);var other=account(false);var client=client();var firstError=new CompletableFuture<String>();var secondError=new CompletableFuture<String>();StompSession first=null,second=null;
  try{first=connect(client,visitor,firstError);second=connect(client,other,secondError);var message=new CompletableFuture<Map<?,?>>();var leaked=new CompletableFuture<Map<?,?>>();
   first.subscribe("/user/queue/notifications",new StompFrameHandler(){public Type getPayloadType(StompHeaders h){return Map.class;}public void handleFrame(StompHeaders h,Object body){message.complete((Map<?,?>)body);}});
   second.subscribe("/user/queue/notifications",new StompFrameHandler(){public Type getPayloadType(StompHeaders h){return Map.class;}public void handleFrame(StompHeaders h,Object body){leaked.complete((Map<?,?>)body);}});
   await().atMost(java.time.Duration.ofSeconds(5)).until(()->registry.getUser(visitor.id())!=null&&registry.getUser(visitor.id()).getSessions().stream().anyMatch(session->!session.getSubscriptions().isEmpty()));
   String id=create("/operations/notifications",notification("TARGETED","GENERAL",List.of(visitor.id())),admin).get("id").asText();for(int i=0;i<100&&!message.isDone();i++)delivery.deliverPending();
   var received=message.get(10,TimeUnit.SECONDS);assertThat(received.get("notificationId")).isEqualTo(id);assertThat(received.containsKey("body")).isFalse();assertThat(received.containsKey("token")).isFalse();assertThat(leaked.isDone()).isFalse();
   second.subscribe("/user/"+visitor.id()+"/queue/notifications",new StompFrameHandler(){public Type getPayloadType(StompHeaders h){return Map.class;}public void handleFrame(StompHeaders h,Object body){}});assertThat(secondError.get(10,TimeUnit.SECONDS)).isIn("ERROR","CLOSED");
   assertThat(call(HttpMethod.GET,"/notifications/"+id,null,visitor).getStatusCode().value()).isEqualTo(200);
  }finally{if(first!=null&&first.isConnected())first.disconnect();disconnectRejectedSession(second);client.stop();}
 }
}
