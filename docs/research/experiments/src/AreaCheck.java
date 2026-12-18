import org.hyf.farming.measure.ImageMeasure;
import java.io.*; import java.util.*;
/** Reads "lat1,lon1;lat2,lon2;..." per line and prints the app's polygon area in m2. */
public class AreaCheck { public static void main(String[] a) throws Exception {
  BufferedReader r = new BufferedReader(new InputStreamReader(System.in)); String line;
  while ((line = r.readLine()) != null) { String[] pts = line.trim().split(";"); double[] la = new double[pts.length], lo = new double[pts.length];
    for (int i = 0; i < pts.length; i++) { String[] f = pts[i].split(","); la[i] = Double.parseDouble(f[0]); lo[i] = Double.parseDouble(f[1]); }
    System.out.println(ImageMeasure.polygonAreaM2(la, lo)); } } }
