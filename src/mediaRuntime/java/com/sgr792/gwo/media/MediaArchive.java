package com.sgr792.gwo.media;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
/** Retired backend type retained for existing render interfaces; no reader or crypto implementation. */
public final class MediaArchive implements AutoCloseable {
    private MediaArchive() {}
    public static MediaArchive open(Path path)throws IOException { throw new IOException("Encrypted content packs are no longer supported; install ordinary content packs"); }
    public List<String> paths(){return List.of();}
    public boolean contains(String path){return false;}
    public byte[] read(String path)throws IOException {throw new IOException("Retired protected resource backend");}
    public RuntimeModel openRuntimeModel(String path)throws IOException {throw new IOException("Retired protected model backend");}
    public RuntimeDrawable openDrawable(String path)throws IOException {throw new IOException("Retired protected draw backend");}
    public void close()throws IOException {}
}
