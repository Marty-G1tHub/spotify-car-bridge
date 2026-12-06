package com.droidforge.spotifycarbridge;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Minimal Dalvik dex reader used only to locate MediaBrowser hook targets by
 * stable string / type / prototype features (not by obfuscated class names).
 *
 * Fail-closed callers must require exactly one match per selector.
 */
final class CarPlusFeatureDex {

    private CarPlusFeatureDex() {}
    static List<String> scan(byte[] dex) {
        if(dex == null || dex.length < 112 || dex[0]!='d' || dex[1]!='e' || dex[2]!='x' || dex[3]!='\n')
            throw new IllegalArgumentException("not dex");
        ByteBuffer buf = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN);

        int stringIdsSize = buf.getInt(56);
        int stringIdsOff = buf.getInt(60);
        int typeIdsSize = buf.getInt(64);
        int typeIdsOff = buf.getInt(68);
        int protoIdsSize = buf.getInt(72);
        int protoIdsOff = buf.getInt(76);
        int methodIdsSize = buf.getInt(88);
        int methodIdsOff = buf.getInt(92);
        int classDefsSize = buf.getInt(96);
        int classDefsOff = buf.getInt(100);

        String[] strings = new String[stringIdsSize];
        for (int i = 0; i < stringIdsSize; i++) {
            int off = buf.getInt(stringIdsOff + 4 * i);
            strings[i] = readString(dex, off);
        }

        String[] types = new String[typeIdsSize];
        for (int i = 0; i < typeIdsSize; i++) {
            types[i] = strings[buf.getInt(typeIdsOff + 4 * i)];
        }

        class Proto {
            final String shorty;
            final String ret;
            final String[] params;
            Proto(String shorty, String ret, String[] params) {
                this.shorty = shorty;
                this.ret = ret;
                this.params = params;
            }
        }
        Proto[] protos = new Proto[protoIdsSize];
        for (int i = 0; i < protoIdsSize; i++) {
            int o = protoIdsOff + 12 * i;
            String shorty = strings[buf.getInt(o)];
            String ret = types[buf.getInt(o + 4)];
            int paramsOff = buf.getInt(o + 8);
            String[] params;
            if (paramsOff == 0) {
                params = new String[0];
            } else {
                int sz = buf.getInt(paramsOff);
                params = new String[sz];
                for (int j = 0; j < sz; j++) {
                    params[j] = types[buf.getShort(paramsOff + 4 + 2 * j) & 0xffff];
                }
            }
            protos[i] = new Proto(shorty, ret, params);
        }

        class MethodId {
            final int classIdx;
            final int protoIdx;
            final String name;
            MethodId(int classIdx, int protoIdx, String name) {
                this.classIdx = classIdx;
                this.protoIdx = protoIdx;
                this.name = name;
            }
        }
        MethodId[] methods = new MethodId[methodIdsSize];
        for (int i = 0; i < methodIdsSize; i++) {
            int o = methodIdsOff + 8 * i;
            int cls = buf.getShort(o) & 0xffff;
            int proto = buf.getShort(o + 2) & 0xffff;
            String name = strings[buf.getInt(o + 4)];
            methods[i] = new MethodId(cls, proto, name);
        }

        Integer needle = indexOf(strings, "ucar.media.bundle.PLAY_MODE");
        List<String> out = new ArrayList<>();
        if (needle == null) return out;
        for (int ci = 0; ci < classDefsSize; ci++) {
            int o = classDefsOff + 32 * ci;
            int classDataOff = buf.getInt(o + 24);
            if (classDataOff == 0 || !types[buf.getInt(o)].equals(
                    "Lcom/oplus/ocar/media/core/UCarMediaBrowserController;")) continue;
            int[] p = {classDataOff};
            int sf = readUleb(dex,p), inf = readUleb(dex,p);
            int dm = readUleb(dex,p), vm = readUleb(dex,p);
            for (int i=0;i<sf+inf;i++) { readUleb(dex,p); readUleb(dex,p); }
            int idx=0;
            for (int i=0;i<dm+vm;i++) {
                if(i==dm) idx=0;
                idx+=readUleb(dex,p);
                int access=readUleb(dex,p), code=readUleb(dex,p);
                MethodId m=methods[idx]; Proto proto=protos[m.protoIdx];
                if ((access & 8)!=0 || !proto.ret.equals("V") || proto.params.length!=0) continue;
                Set<Integer> refs=new HashSet<>();
                collectCodeRefs(dex,code,refs,new HashSet<>());
                if(refs.contains(needle)) out.add(m.name);
            }
        }
        return out;
    }

    private static Integer indexOf(String[] arr, String target) {
        for (int i = 0; i < arr.length; i++) {
            if (target.equals(arr[i])) {
                return i;
            }
        }
        return null;
    }

    private static String descriptorToBinaryName(String desc) {
        if (desc == null || desc.length() < 3 || desc.charAt(0) != 'L' || desc.charAt(desc.length() - 1) != ';') {
            return null;
        }
        return desc.substring(1, desc.length() - 1).replace('/', '.');
    }

    private static String readString(byte[] dex, int off) {
        int[] p = new int[]{off};
        readUleb(dex, p); // utf16 length
        int start = p[0];
        int end = start;
        while (end < dex.length && dex[end] != 0) {
            end++;
        }
        return new String(dex, start, end - start, StandardCharsets.UTF_8);
    }

    private static int readUleb(byte[] dex, int[] p) {
        int result = 0;
        int shift = 0;
        while (true) {
            int b = dex[p[0]++] & 0xff;
            result |= (b & 0x7f) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
        }
    }

    /** Walk insns; collect const-string / const-string/jumbo / const-class indices. */
    private static void collectCodeRefs(
            byte[] dex, int codeOff, Set<Integer> strRefs, Set<Integer> typeRefs) {
        if (codeOff <= 0) {
            return;
        }
        ByteBuffer buf = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN);
        int insnsSize = buf.getInt(codeOff + 12);
        int start = codeOff + 16;
        int end = start + insnsSize * 2;
        if (insnsSize < 0 || end < start || end > dex.length) throw new IllegalArgumentException("code bounds");
        int pos = start;
        while (pos + 2 <= end) {
            int op = dex[pos] & 0xff;
            if (op == 0x1a && pos + 4 <= end) { // const-string
                strRefs.add(buf.getShort(pos + 2) & 0xffff);
                pos += 4;
                continue;
            }
            if (op == 0x1b && pos + 6 <= end) { // const-string/jumbo
                strRefs.add(buf.getInt(pos + 2));
                pos += 6;
                continue;
            }
            if (op == 0x1c && pos + 4 <= end) { // const-class
                typeRefs.add(buf.getShort(pos + 2) & 0xffff);
                pos += 4;
                continue;
            }
            if (op == 0x26 || op == 0x2b || op == 0x2c) {
                // fill-array-data / packed-switch / sparse-switch — 3 code units
                pos += 6;
                continue;
            }
            if (op == 0 && pos + 4 <= end) {
                int payload = dex[pos + 1] & 255;
                int size = buf.getShort(pos + 2) & 65535;
                if (payload == 1) { pos += (4 + 2 * size) * 2; continue; }
                if (payload == 2) { pos += (2 + 4 * size) * 2; continue; }
                if (payload == 3 && pos + 8 <= end) {
                    long n = Integer.toUnsignedLong(buf.getInt(pos + 4));
                    long bytes = 8L + ((n * size + 1) / 2) * 2;
                    if(bytes > end - pos) throw new IllegalArgumentException("payload bounds");
                    pos += (int)bytes; continue;
                }
            }
            int w = insnWidthUnits(op);
            pos += w * 2;
        }
    }

    /** Dalvik code-unit widths for non-payload opcodes (sufficient for ref scan). */
    static int insnWidthUnits(int op) {
        if(op==0x18) return 5;
        if(op==0xfa || op==0xfb) return 4;
        if(op==0x03 || op==0x06 || op==0x09 || op==0x14 || op==0x17 || op==0x1b
                || (op>=0x24 && op<=0x26) || (op>=0x2a && op<=0x2c)
                || (op>=0x6e && op<=0x72) || (op>=0x74 && op<=0x78)
                || op==0xfc || op==0xfd) return 3;
        if(op==0x02 || op==0x05 || op==0x08 || op==0x13 || op==0x15 || op==0x16
                || op==0x19 || op==0x1a || op==0x1c || op==0x1f || op==0x20
                || op==0x22 || op==0x23 || op==0x29 || (op>=0x2d && op<=0x3d)
                || (op>=0x44 && op<=0x6d) || (op>=0x90 && op<=0xaf)
                || (op>=0xd0 && op<=0xe2) || op==0xfe || op==0xff) return 2;
        return 1;
    }
}
