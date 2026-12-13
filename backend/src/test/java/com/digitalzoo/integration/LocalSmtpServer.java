package com.digitalzoo.integration;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Loopback-only SMTP protocol fixture. Never forwards mail or logs message/auth data. */
final class LocalSmtpServer implements AutoCloseable {
    static final String USER="sender@example.test", PASSWORD="fixture-smtp-password";
    record Message(String recipient,String text) { }
    final ServerSocket socket;
    final ExecutorService clients=Executors.newVirtualThreadPerTaskExecutor();
    final List<Message> accepted=new CopyOnWriteArrayList<>();
    volatile boolean rejectAuthentication;
    volatile CountDownLatch waitingForAcceptance,allowAcceptance;
    volatile boolean closed;
    LocalSmtpServer() {
        try { socket=new ServerSocket(0,20,InetAddress.getLoopbackAddress()); }
        catch(IOException failure) { throw new IllegalStateException("Could not bind loopback SMTP fixture",failure); }
        Thread.ofVirtual().start(()->{
            while(!closed) try { Socket client=socket.accept();clients.submit(()->handle(client)); }
            catch(IOException ignored) { if(!closed) throw new IllegalStateException("SMTP fixture accept failed"); }
        });
    }
    int port() { return socket.getLocalPort(); }
    private void handle(Socket connection) {
        try(connection) {
            connection.setSoTimeout(15000);
            var input=new BufferedReader(new InputStreamReader(connection.getInputStream(),StandardCharsets.US_ASCII));
            var output=new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(),StandardCharsets.US_ASCII));
            reply(output,"220 localhost fixture ESMTP");boolean authenticated=false;String recipient="";
            for(String line;(line=input.readLine())!=null;) {
                if(line.startsWith("EHLO")||line.startsWith("HELO")) reply(output,"250-localhost\r\n250 AUTH PLAIN");
                else if(line.startsWith("AUTH PLAIN")) {
                    String encoded=line.length()>11?line.substring(11).trim():"";
                    if(encoded.isEmpty()) { reply(output,"334 ");encoded=input.readLine(); }
                    String decoded=new String(Base64.getDecoder().decode(encoded),StandardCharsets.UTF_8);
                    authenticated=!rejectAuthentication&&decoded.endsWith("\0"+USER+"\0"+PASSWORD);
                    reply(output,authenticated?"235 2.7.0 Authentication successful":"535 5.7.8 Authentication rejected");
                } else if(line.startsWith("MAIL FROM:")) reply(output,authenticated?"250 2.1.0 OK":"530 Authentication required");
                else if(line.startsWith("RCPT TO:")) { recipient=line.substring(8).trim().replace("<","").replace(">","");reply(output,"250 2.1.5 OK"); }
                else if(line.equals("DATA")) {
                    reply(output,"354 Send message ending in a dot");var data=new StringBuilder();
                    while((line=input.readLine())!=null&&!line.equals(".")) data.append(line.startsWith("..")?line.substring(1):line).append("\r\n");
                    var mime=new MimeMessage(Session.getInstance(new Properties()),new ByteArrayInputStream(data.toString().getBytes(StandardCharsets.US_ASCII)));
                    CountDownLatch waiting=waitingForAcceptance,allow=allowAcceptance;
                    if(waiting!=null) waiting.countDown();
                    if(allow!=null&&!allow.await(10,TimeUnit.SECONDS)) { reply(output,"451 Fixture acceptance timeout");continue; }
                    accepted.add(new Message(recipient,(String)mime.getContent()));
                    reply(output,"250 2.0.0 Message accepted");
                } else if(line.equals("QUIT")) { reply(output,"221 Bye");break; }
                else if(line.equals("RSET")||line.equals("NOOP")) reply(output,"250 OK");
                else reply(output,"502 Command not implemented");
            }
        } catch(Exception ignored) { /* A rejected/timed-out client is expected in negative tests. */ }
    }
    private static void reply(BufferedWriter output,String line) throws IOException { output.write(line+"\r\n");output.flush(); }
    Message message(String recipient) { return accepted.stream().filter(message->message.recipient().equals(recipient)).reduce((a,b)->b).orElseThrow(); }
    @Override public void close() throws IOException { closed=true;socket.close();clients.shutdownNow(); }
}
