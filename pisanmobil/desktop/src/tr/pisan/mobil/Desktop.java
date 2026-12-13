package tr.pisan.mobil;

/** PisanKopru.jar: bilgisayarda yerel köprüyü açar ve Pisan Mobil'i tarayıcıda başlatır. */
public class Desktop {
    public static void main(String[] a) throws Exception {
        System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
        Bridge b = new Bridge(new android.content.Context());
        b.start();
        String url = "http://127.0.0.1:" + b.port + "/";
        System.out.println("Pisan Mobil köprüsü çalışıyor: " + url);
        System.out.println("Tarayıcıda bu adresi aç (ya da PisanMobil.html dosyasını). Kapatmak için bu pencereyi kapat.");
        if (a.length == 0 || !a[0].equals("--no-browser")) {
            try { java.awt.Desktop.getDesktop().browse(new java.net.URI(url)); } catch (Throwable t) { }
        }
        b.join();
    }
}
