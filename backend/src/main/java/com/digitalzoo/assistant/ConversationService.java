package com.digitalzoo.assistant;

import com.digitalzoo.common.ApiException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Service;

/** Volatile session memory only. Questions are never persisted or logged. */
@Service
public class ConversationService {
    private static final long TTL = 20 * 60;
    private static final class Conversation {
        final Deque<String> questions = new ArrayDeque<>();
        long touched = Instant.now().getEpochSecond();
    }
    private record Window(long start, int count) { }
    private final Map<String, Conversation> sessions = new HashMap<>();
    private final Map<String, Window> requests = new HashMap<>();
    private final Semaphore slots = new Semaphore(2);
    private final KnowledgeIndex index;
    private final RetrievalService retrieval;
    private final AnswerService answers;
    public ConversationService(KnowledgeIndex index, RetrievalService retrieval, AnswerService answers) { this.index = index; this.retrieval = retrieval; this.answers = answers; }
    private synchronized Conversation acquire(String user, UUID id) {
        long now = Instant.now().getEpochSecond();
        sessions.entrySet().removeIf(entry -> now - entry.getValue().touched > TTL);
        requests.entrySet().removeIf(entry -> now - entry.getValue().start() >= 60);
        Window window = requests.getOrDefault(user, new Window(now, 0));
        if (window.count() >= 10 || (requests.size() >= 1000 && !requests.containsKey(user))) throw limited();
        requests.put(user, new Window(window.start(), window.count() + 1));
        String key = user + ":" + id;
        if (sessions.size() >= 256 && !sessions.containsKey(key)) throw limited();
        Conversation session = sessions.computeIfAbsent(key, ignored -> new Conversation());
        session.touched = now;
        return session;
    }
    public AnswerService.Answer ask(String user, UUID id, String question) {
        index.requireConfigured();
        String clean = question.strip();
        if (clean.isEmpty() || clean.codePoints().anyMatch(code -> Character.isISOControl(code) && code != '\n' && code != '\t')) {
            throw new ApiException(400, "INVALID_QUESTION", "Enter a question in English, Hindi or Kannada.");
        }
        Conversation session = acquire(user, id);
        if (!slots.tryAcquire()) throw limited();
        try {
            synchronized (session) {
                String language = RetrievalService.answerLanguage(clean);
                String group = RetrievalService.route(clean);
                String query = clean;
                if (!session.questions.isEmpty() && clean.length() <= 100
                        && clean.toLowerCase(Locale.ROOT).matches("(?s).*(\\bthey\\b|\\btheir\\b|\\bthem\\b|\\bit\\b|what about|how about|उन|उस|वे |वह |और |ಅವು|ಅದು|ಅದರ).*")) {
                    String previous = session.questions.getLast();
                    query = previous + "\nFollow-up question: " + clean;
                    if (group.equals("education")) group = RetrievalService.route(previous);
                }
                var evidence = retrieval.retrieve(query, group);
                var result = answers.generate(query, language, evidence);
                session.questions.addLast(query.length() <= 2400 ? query : clean);
                while (session.questions.size() > 4) session.questions.removeFirst();
                session.touched = Instant.now().getEpochSecond();
                return result;
            }
        } finally { slots.release(); }
    }
    public synchronized void clear(String user, UUID id) { sessions.remove(user + ":" + id); }
    private static ApiException limited() { return new ApiException(429, "AI_RATE_LIMIT", "The assistant is busy or the question limit was reached. Please wait a minute and retry."); }
}
