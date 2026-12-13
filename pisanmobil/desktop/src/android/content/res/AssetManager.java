package android.content.res;
import java.io.*;
/** Masaüstü: varlıklar jar içinden (classpath) okunur. */
public class AssetManager {
  public InputStream open(String p) throws IOException { InputStream in = AssetManager.class.getResourceAsStream("/" + p); if (in == null) throw new FileNotFoundException(p); return in; }
}
