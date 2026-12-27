import java.io.*;
import java.util.*;
import java.util.zip.*;

public class ZipAlign {
    static class CountingOutputStream extends FilterOutputStream {
        long count = 0;
        CountingOutputStream(OutputStream out) { super(out); }
        @Override public void write(int b) throws IOException { out.write(b); count++; }
        @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); count += len; }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("Usage: ZipAlign <in.apk> <out.apk>");
            System.exit(1);
        }
        File inFile = new File(args[0]);
        File outFile = new File(args[1]);
        try (ZipFile zf = new ZipFile(inFile);
             CountingOutputStream cos = new CountingOutputStream(new BufferedOutputStream(new FileOutputStream(outFile)));
             ZipOutputStream zos = new ZipOutputStream(cos)) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            byte[] buf = new byte[65536];
            while (entries.hasMoreElements()) {
                ZipEntry src = entries.nextElement();
                String name = src.getName();
                ZipEntry dst = new ZipEntry(name);
                byte[] data;
                try (InputStream is = zf.getInputStream(src)) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    int n;
                    while ((n = is.read(buf)) > 0) baos.write(buf, 0, n);
                    data = baos.toByteArray();
                }
                boolean isSo = name.endsWith(".so");
                boolean store = name.equals("resources.arsc") || isSo;
                if (store) {
                    zos.flush();
                    long offset = cos.count;
                    dst.setMethod(ZipEntry.STORED);
                    dst.setSize(data.length);
                    dst.setCompressedSize(data.length);
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    dst.setCrc(crc.getValue());
                    int align = isSo ? 16384 : 4;
                    int nameLen = name.getBytes("UTF-8").length;
                    long headerSize = 30 + nameLen;
                    int mod = (int) ((offset + headerSize) % align);
                    if (mod != 0) {
                        int pad = align - mod;
                        dst.setExtra(new byte[pad]);
                    }
                    zos.putNextEntry(dst);
                    zos.write(data);
                    zos.closeEntry();
                    zos.flush();
                } else {
                    dst.setMethod(ZipEntry.DEFLATED);
                    zos.putNextEntry(dst);
                    zos.write(data);
                    zos.closeEntry();
                    zos.flush();
                }
            }
        }
    }
}
