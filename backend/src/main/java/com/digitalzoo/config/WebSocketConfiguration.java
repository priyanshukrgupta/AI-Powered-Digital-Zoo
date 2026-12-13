package com.digitalzoo.config;
import com.digitalzoo.security.IdentityService;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Configuration @ConditionalOnWebApplication @EnableWebSocketMessageBroker
public class WebSocketConfiguration implements WebSocketMessageBrokerConfigurer {
 private final JwtDecoder decoder;private final IdentityService identities;private final CorsProperties origins;private final Map<String,Jwt> sessions=new ConcurrentHashMap<>();
 public WebSocketConfiguration(JwtDecoder decoder,IdentityService identities,CorsProperties origins){this.decoder=decoder;this.identities=identities;this.origins=origins;}
 @Override public void registerStompEndpoints(StompEndpointRegistry registry){registry.addEndpoint("/ws").setAllowedOrigins(origins.allowedOrigins().toArray(String[]::new));}
 @Bean(name={"notificationHeartbeatScheduler","taskScheduler"}) public ThreadPoolTaskScheduler notificationHeartbeatScheduler(){var scheduler=new ThreadPoolTaskScheduler();scheduler.setPoolSize(4);scheduler.setThreadNamePrefix("zoo-worker-");return scheduler;}
 @Override public void configureMessageBroker(MessageBrokerRegistry registry){registry.enableSimpleBroker("/queue").setHeartbeatValue(new long[]{10000,10000}).setTaskScheduler(notificationHeartbeatScheduler());registry.setUserDestinationPrefix("/user");registry.setApplicationDestinationPrefixes("/app");}
 @Override public void configureWebSocketTransport(WebSocketTransportRegistration registration){registration.setMessageSizeLimit(16384).setSendBufferSizeLimit(65536).setSendTimeLimit(10000).setTimeToFirstMessage(10000);}
 @Override public void configureClientInboundChannel(ChannelRegistration registration){registration.interceptors(new ChannelInterceptor(){@Override public Message<?> preSend(Message<?> message,MessageChannel channel){
  var headers=MessageHeaderAccessor.getAccessor(message,StompHeaderAccessor.class);if(headers==null)return message;StompCommand command=headers.getCommand();String session=headers.getSessionId();String authorization=headers.getFirstNativeHeader("Authorization");if(authorization!=null)headers.removeNativeHeader("Authorization");
  if(command==StompCommand.CONNECT){if(authorization==null||!authorization.startsWith("Bearer ")||authorization.length()>8192||sessions.size()>=1000)throw denied();var jwt=decoder.decode(authorization.substring(7));headers.setUser(identities.authenticate(jwt));sessions.put(session,jwt);return message;}
  if(command==StompCommand.DISCONNECT){sessions.remove(session);return message;}
  var jwt=sessions.get(session);if(jwt==null||jwt.getExpiresAt()==null||!jwt.getExpiresAt().isAfter(Instant.now()))throw denied();identities.authenticate(jwt);
  if(command==StompCommand.SEND||command==StompCommand.BEGIN||command==StompCommand.COMMIT||command==StompCommand.ABORT)throw denied();
  if(command==StompCommand.SUBSCRIBE&&!"/user/queue/notifications".equals(headers.getDestination()))throw denied();return message;
 }});}
 @Override public void configureClientOutboundChannel(ChannelRegistration registration){registration.interceptors(new ChannelInterceptor(){@Override public Message<?> preSend(Message<?> message,MessageChannel channel){var headers=MessageHeaderAccessor.getAccessor(message,SimpMessageHeaderAccessor.class);if(headers==null||headers.getMessageType()!=org.springframework.messaging.simp.SimpMessageType.MESSAGE)return message;var jwt=sessions.get(headers.getSessionId());try{if(jwt==null||jwt.getExpiresAt()==null||!jwt.getExpiresAt().isAfter(Instant.now()))return null;identities.authenticate(jwt);return message;}catch(RuntimeException invalid){return null;}}});}
 private org.springframework.security.access.AccessDeniedException denied(){return new org.springframework.security.access.AccessDeniedException("Messaging access denied");}
 @EventListener public void disconnected(SessionDisconnectEvent event){sessions.remove(event.getSessionId());}
}
