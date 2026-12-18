import org.hyf.farming.ai.LocalAssistant;
import org.hyf.farming.data.*;
import java.nio.file.*; import java.util.*; import java.nio.charset.StandardCharsets;
public class FtsCheck {
  public static void main(String[] a) throws Exception {
    Db db = new Db(); Base64.Decoder dec = Base64.getDecoder(); String[] cols = {"id","title","summary","body","tags","status","source"};
    for (String line : Files.readAllLines(Paths.get(a[0], "articles.tsv"))) { String[] f = line.split("\t", -1); Row r = new Row();
      for (int i = 0; i < cols.length; i++) r.put(cols[i], new String(dec.decode(f[i]), StandardCharsets.UTF_8)); db.articles.add(r); }
    for (String line : Files.readAllLines(Paths.get(a[0], "questions.tsv"), StandardCharsets.UTF_8)) {
      if (line.trim().isEmpty()) continue;
      List<String> t = LocalAssistant.terms(line.split("\t")[1]);
      StringBuilder m = new StringBuilder(); for (String x : t) m.append(m.length() > 0 ? " OR " : "").append(x).append('*');
      StringBuilder ids = new StringBuilder();
      if (m.length() > 0) for (Row r : db.rows("x articles_fts MATCH ?", m.toString())) ids.append(r.s("id")).append(',');
      System.out.println(m + "\t" + ids);
    } } }
