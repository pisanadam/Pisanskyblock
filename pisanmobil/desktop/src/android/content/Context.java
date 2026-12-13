package android.content;
import java.io.File;
/** Masaüstü: önbellek kullanıcı klasöründe (~/.pisanmobil). */
public class Context {
  final File files = new File(System.getProperty("user.home"), ".pisanmobil");
  public Context() { files.mkdirs(); }
  public android.content.res.AssetManager getAssets() { return new android.content.res.AssetManager(); }
  public File getFilesDir() { return files; }
}
