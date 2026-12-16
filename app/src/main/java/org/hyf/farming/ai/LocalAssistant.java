package org.hyf.farming.ai;

import org.hyf.farming.data.Db;
import org.hyf.farming.data.Row;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Built-in offline assistant (AI-02 / AI-03): retrieval from the local knowledge base with citations, plus simple rules.
 * It never invents recommendations; when the evidence is weak it says so and points to Expert Service.
 * A generative model delivered as a .hyfai package could replace {@link #compose} on capable devices.
 */
public final class LocalAssistant {
    private LocalAssistant() {}

    public static final String ENGINE = "HYF Retrieval Assistant 0.1 (built-in, rule-based)";

    public static final class Answer {
        public final String text;
        public final List<Row> sources;
        public final boolean confident;

        Answer(String text, List<Row> sources, boolean confident) {
            this.text = text;
            this.sources = sources;
            this.confident = confident;
        }

        public String citationIds() {
            StringBuilder sb = new StringBuilder();
            for (Row r : sources) sb.append(sb.length() > 0 ? "," : "").append(r.s("id"));
            return sb.toString();
        }
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "the", "and", "for", "what", "which", "how", "can", "this", "that", "with", "are", "is", "it", "its", "my", "on", "in",
            "of", "to", "do", "does", "should", "would", "could", "i", "we", "you", "a", "an", "be", "there", "when", "why",
            "about", "from", "have", "has", "will", "any", "some", "your", "our", "me", "please", "tell", "know", "need",
            "want", "use", "using", "best", "way", "get", "into", "they", "them", "their", "these", "those", "than", "then",
            "also", "more", "most", "very", "much", "many", "after", "before", "during", "between", "under", "over", "leaf",
            "leaves", "plant", "plants", "crop", "crops", "field", "fields", "problem", "help", "thing", "see", "look", "like",
            "here", "now", "today", "doing"));

    /** Terms too generic to count as evidence on their own. */
    private static final Set<String> GENERIC = new HashSet<>(Arrays.asList(
            "rice", "maize", "corn", "wheat", "soybean", "tomato", "control", "manage", "management", "disease", "pest",
            "yield", "grow", "growing", "farm", "farming", "water", "spray", "time"));

    public static List<String> terms(String q) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String t : q.toLowerCase(Locale.US).split("[^a-z0-9]+")) {
            if (t.length() < 3 || STOP.contains(t)) continue;
            if (t.endsWith("ies") && t.length() > 4) t = t.substring(0, t.length() - 3) + "y";
            else if (t.endsWith("s") && !t.endsWith("ss") && t.length() > 4) t = t.substring(0, t.length() - 1);
            out.add(t);
        }
        return new ArrayList<>(out);
    }

    /** Full-text search used by the assistant and the Data Browser. */
    public static List<Row> search(Db db, List<String> terms, int limit) {
        if (terms.isEmpty()) return new ArrayList<>();
        StringBuilder m = new StringBuilder();
        for (String t : terms) m.append(m.length() > 0 ? " OR " : "").append(t).append('*');
        List<Row> rows = db.rows("SELECT a.* FROM articles a JOIN articles_fts f ON f.docid=a.id WHERE articles_fts MATCH ? LIMIT 60", m.toString());
        for (Row r : rows) r.put("_score", String.valueOf(score(r, terms)));
        Collections.sort(rows, (x, y) -> Double.compare(y.d("_score"), x.d("_score")));
        return rows.size() > limit ? new ArrayList<>(rows.subList(0, limit)) : rows;
    }

    private static double score(Row r, List<String> terms) {
        String title = r.s("title").toLowerCase(Locale.US), tags = r.s("tags").toLowerCase(Locale.US);
        String body = (r.s("summary") + " " + r.s("body")).toLowerCase(Locale.US);
        double s = 0;
        for (String t : terms) {
            double w = GENERIC.contains(t) ? 0.3 : 1.0;
            if (title.contains(t)) s += 4 * w;
            if (tags.contains(t)) s += 2 * w;
            int idx = 0, n = 0;
            while ((idx = body.indexOf(t, idx)) >= 0 && n < 5) {
                n++;
                idx += t.length();
            }
            s += n * 0.6 * w;
        }
        return s;
    }

    private static boolean specificMatch(Row r, List<String> terms) {
        String all = (r.s("title") + " " + r.s("tags") + " " + r.s("body")).toLowerCase(Locale.US);
        for (String t : terms) if (!GENERIC.contains(t) && all.contains(t)) return true;
        return false;
    }

    /**
     * Answers a question. {@code previous} is the user's previous question in this conversation and is used to
     * resolve short follow-ups such as "how do I control it?" (multi-turn).
     */
    public static Answer answer(Db db, String question, String previous, String imageNote) {
        List<String> t = terms(question);
        boolean followUp = previous != null && (t.size() <= 2 || question.toLowerCase(Locale.US).matches(".*\\b(it|this|that|them)\\b.*"));
        if (followUp) for (String p : terms(previous)) if (!t.contains(p)) t.add(p);

        List<Row> hits = search(db, t, 3);
        List<Row> good = new ArrayList<>();
        for (Row r : hits) if (r.d("_score") >= 3 && specificMatch(r, t)) good.add(r);
        return compose(question, t, good, imageNote);
    }

    private static Answer compose(String question, List<String> t, List<Row> src, String imageNote) {
        StringBuilder sb = new StringBuilder();
        if (imageNote != null) sb.append(imageNote).append("\n\n");
        if (src.isEmpty()) {
            sb.append("I could not find enough evidence in the local knowledge base to answer this reliably, ")
                    .append("so I will not guess a recommendation.\n\n")
                    .append("Try: name the crop and the symptom (e.g. \"rice leaf spindle-shaped lesions\"), browse the Data Browser, ")
                    .append("or send the question to an expert using Expert Service.");
            return new Answer(sb.toString(), src, false);
        }
        Row top = src.get(0);
        sb.append("Most relevant: ").append(top.s("title")).append(" [1]\n");
        sb.append(top.s("summary")).append(" [1]\n\n");
        List<String> sentences = pick(top.s("body"), t, 5);
        for (String s : sentences) sb.append("• ").append(s).append(" [1]\n");
        for (int i = 1; i < src.size(); i++) {
            List<String> extra = pick(src.get(i).s("body"), t, 1);
            if (!extra.isEmpty())
                sb.append("• ").append(extra.get(0)).append(" [").append(i + 1).append("]\n");
        }
        sb.append("\nSources:\n");
        for (int i = 0; i < src.size(); i++)
            sb.append("[").append(i + 1).append("] ").append(src.get(i).s("title")).append(" — ")
                    .append(src.get(i).s("status").equals("sample") ? "sample content, not yet institute-approved" : src.get(i).s("source"))
                    .append("\n");
        sb.append("\nAdvisory only. Confirm the diagnosis in the field. Use only registered products and follow the label. ")
                .append("Consult an expert for high-risk decisions.");
        return new Answer(sb.toString(), src, true);
    }

    /** Picks up to n body sentences that mention the query terms, in document order. */
    private static List<String> pick(String body, List<String> terms, int n) {
        String[] sentences = body.split("(?<=[.!?])\\s+");
        List<int[]> scored = new ArrayList<>();
        for (int i = 0; i < sentences.length; i++) {
            String s = sentences[i].toLowerCase(Locale.US);
            int sc = 0;
            for (String t : terms) if (s.contains(t)) sc += GENERIC.contains(t) ? 1 : 3;
            if (s.startsWith("control") || s.contains("apply") || s.contains("use ")) sc += 1;
            if (sc > 0) scored.add(new int[]{i, sc});
        }
        Collections.sort(scored, (a, b) -> b[1] - a[1]);
        List<int[]> top = new ArrayList<>(scored.subList(0, Math.min(n, scored.size())));
        Collections.sort(top, (a, b) -> a[0] - b[0]);
        List<String> out = new ArrayList<>();
        for (int[] x : top) out.add(sentences[x[0]].trim());
        return out;
    }
}
