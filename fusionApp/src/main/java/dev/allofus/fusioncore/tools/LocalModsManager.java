package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import dev.allofus.fusioncore.BuildConfig;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;

public final class LocalModsManager {
    private static final String PREFS="kaiodev_local_mods";
    private static final long MAX_BYTES=64L*1024L*1024L;
    private static final Pattern NAME=Pattern.compile("[A-Za-z0-9][A-Za-z0-9._ ()-]{0,150}\\.dll",Pattern.CASE_INSENSITIVE);
    private LocalModsManager(){}

    public static final class Mod {
        public final String name;
        public final long bytes;
        public final boolean enabled;
        Mod(String n,long b,boolean e){name=n;bytes=b;enabled=e;}
    }

    private static File root(Context c){
        return new File(Utilities.getExternalFusionCoreDirectory(BuildConfig.TARGET_PACKAGE,null),"BepInEx");
    }
    private static File active(Context c){return new File(root(c),"plugins");}
    private static File disabled(Context c){return new File(root(c),"DopzyDesativados");}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    private static void folders(Context c)throws IOException{
        for(File f:new File[]{active(c),disabled(c)}) if(!f.isDirectory()&&!f.mkdirs()) throw new IOException("Não foi possível criar "+f);
    }

    public static List<Mod> list(Context c)throws IOException{
        folders(c);
        List<Mod> out=new ArrayList<>();
        SharedPreferences p=prefs(c);
        for(Map.Entry<String,?> e:p.getAll().entrySet()){
            String n=e.getKey(); Object v=e.getValue();
            if(!(v instanceof String)||!safe(n))continue;
            File a=new File(active(c),n),d=new File(disabled(c),n),f=a.isFile()?a:(d.isFile()?d:null);
            if(f==null){p.edit().remove(n).apply();continue;}
            try{
                if(!hash(f).equalsIgnoreCase((String)v)){
                    f.delete();p.edit().remove(n).apply();continue;
                }
            }catch(IOException ex){continue;}
            out.add(new Mod(n,f.length(),a.isFile()));
        }
        out.sort(Comparator.comparing(m->m.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    public static String importDll(Context c,Uri uri)throws IOException{
        folders(c);
        String name=fileName(c,uri);
        if(reserved(c,name))throw new IOException("Esse nome pertence a um mod do Kaiodev. Renomeie a DLL antes de importar.");
        name=unique(name,active(c),disabled(c));
        File temp=File.createTempFile(".kaiodev-import-",".tmp",active(c));
        File target=new File(active(c),name);
        MessageDigest digest=digest();
        long total=0;boolean done=false;
        try(InputStream in=c.getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(temp)){
            if(in==null)throw new IOException("Não foi possível abrir o arquivo.");
            byte[] b=new byte[16384];int n;
            while((n=in.read(b))!=-1){
                total+=n;if(total>MAX_BYTES)throw new IOException("A DLL ultrapassa 64 MB.");
                digest.update(b,0,n);out.write(b,0,n);
            }
            out.getFD().sync();
        }catch(IOException e){temp.delete();throw e;}
        try{
            if(total<512||!managed(temp))throw new IOException("O arquivo não parece ser uma DLL C#/.NET para BepInEx.");
            if(!temp.renameTo(target)){copy(temp,target);temp.delete();}
            done=true;
            prefs(c).edit().putString(name,hex(digest.digest())).apply();
            return name;
        }finally{if(!done){temp.delete();target.delete();}}
    }

    public static void setEnabled(Context c,Mod m,boolean enabled)throws IOException{
        folders(c);if(enabled==m.enabled)return;
        String expected=prefs(c).getString(m.name,null);
        if(expected==null)throw new IOException("DLL não registrada.");
        File from=m.enabled?active(c):disabled(c),to=enabled?active(c):disabled(c);
        File src=new File(from,m.name),dst=new File(to,m.name);
        child(src,from);
        if(!src.isFile()||!hash(src).equalsIgnoreCase(expected))throw new IOException("DLL alterada ou ausente. Importe novamente.");
        if(dst.exists())throw new IOException("Já existe uma DLL com esse nome.");
        move(src,dst);
    }

    public static void delete(Context c,Mod m)throws IOException{
        File dir=m.enabled?active(c):disabled(c),f=new File(dir,m.name);
        child(f,dir);
        if(f.exists()&&!f.delete())throw new IOException("Não foi possível excluir "+m.name);
        prefs(c).edit().remove(m.name).apply();
    }

    public static Set<String> verifiedPluginNames(Context c,File bepInExDir){
        Set<String> ok=new HashSet<>();File plugins=new File(bepInExDir,"plugins");
        SharedPreferences p=prefs(c);
        for(Map.Entry<String,?> e:p.getAll().entrySet()){
            String n=e.getKey();Object v=e.getValue();
            if(!(v instanceof String)||!safe(n))continue;
            File f=new File(plugins,n);if(!f.isFile())continue;
            try{
                if(hash(f).equalsIgnoreCase((String)v))ok.add(n);
                else p.edit().remove(n).apply();
            }catch(IOException ignored){}
        }
        return ok;
    }

    private static boolean reserved(Context c,String n){
        for(ModsManager.Mod m:ModsManager.catalog(c))if(m.file.equalsIgnoreCase(n))return true;
        for(String f:ModsManager.retiredFiles(c))if(f.equalsIgnoreCase(n))return true;
        for(String f:ModsManager.removedFiles(c))if(f.equalsIgnoreCase(n))return true;
        return false;
    }
    private static String fileName(Context c,Uri uri)throws IOException{
        String n=uri.getLastPathSegment();
        try(Cursor cur=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cur!=null&&cur.moveToFirst()){int i=cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(i>=0&&cur.getString(i)!=null)n=cur.getString(i);}
        }catch(Exception ignored){}
        if(n==null)throw new IOException("Nome do arquivo ausente.");
        n=n.replace('\\','/');n=n.substring(n.lastIndexOf('/')+1).trim();
        n=n.replaceAll("[\\x00-\\x1f\\x7f/:*?\"<>|]","_");
        if(!safe(n))throw new IOException("Selecione um arquivo .dll com nome válido.");
        return n;
    }
    private static boolean safe(String n){return n!=null&&NAME.matcher(n).matches()&&!n.contains("..")&&!n.contains("/")&&!n.contains("\\");}
    private static String unique(String n,File a,File d)throws IOException{
        if(!new File(a,n).exists()&&!new File(d,n).exists())return n;
        int dot=n.lastIndexOf('.');String base=n.substring(0,dot),ext=n.substring(dot);
        for(int i=2;i<1000;i++){String x=base+" ("+i+")"+ext;if(!new File(a,x).exists()&&!new File(d,x).exists())return x;}
        throw new IOException("Muitas cópias dessa DLL.");
    }
    private static void child(File f,File parent)throws IOException{
        if(!f.getCanonicalFile().getParentFile().equals(parent.getCanonicalFile()))throw new IOException("Caminho de DLL inválido.");
    }
    private static void move(File a,File b)throws IOException{if(a.renameTo(b))return;copy(a,b);if(!a.delete()){b.delete();throw new IOException("Falha ao mover DLL.");}}
    private static void copy(File a,File b)throws IOException{
        try(InputStream in=new FileInputStream(a);FileOutputStream out=new FileOutputStream(b)){
            byte[] x=new byte[16384];int n;while((n=in.read(x))!=-1)out.write(x,0,n);out.getFD().sync();
        }catch(IOException e){b.delete();throw e;}
    }
    private static boolean managed(File f){
        try(RandomAccessFile in=new RandomAccessFile(f,"r")){
            long len=in.length();if(len<512||u16(in,0)!=0x5a4d)return false;
            long pe=u32(in,0x3c);if(pe<64||pe>len-100||u32(in,pe)!=0x4550)return false;
            int sections=u16(in,pe+6),optSize=u16(in,pe+20);if(sections<1||sections>96)return false;
            long opt=pe+24;int magic=u16(in,opt);
            long dirs=magic==0x10b?opt+96:(magic==0x20b?opt+112:-1);
            long count=magic==0x10b?opt+92:opt+108;
            return dirs>=0&&u32(in,count)>=15&&dirs+120<=opt+optSize&&u32(in,dirs+112)!=0;
        }catch(Exception e){return false;}
    }
    private static int u16(RandomAccessFile f,long p)throws IOException{f.seek(p);return f.readUnsignedByte()|(f.readUnsignedByte()<<8);}
    private static long u32(RandomAccessFile f,long p)throws IOException{f.seek(p);return (long)f.readUnsignedByte()|((long)f.readUnsignedByte()<<8)|((long)f.readUnsignedByte()<<16)|((long)f.readUnsignedByte()<<24);}
    private static String hash(File f)throws IOException{
        MessageDigest d=digest();try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return hex(d.digest());
    }
    private static MessageDigest digest(){try{return MessageDigest.getInstance("SHA-256");}catch(Exception e){throw new IllegalStateException(e);}}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x));return s.toString();}
}
