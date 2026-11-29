package dev.allofus.fusioncore.tools;
import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.system.Os;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class GroqConfig {
 public static final String ENV_KEY="CRICRI_GROQ_KEY", ENV_MODEL="CRICRI_GROQ_MODEL";
 private static final String ALIAS="cricri_groq_key", FILE="cricri-groq.bin", PREFS="cricri_groq", DEFAULT_MODEL="openai/gpt-oss-20b";
 private GroqConfig(){}
 public static boolean temChave(Context c){return arquivo(c).isFile();}
 public static String modelo(Context c){return c.getSharedPreferences(PREFS,0).getString("model",DEFAULT_MODEL);}
 public static void salvarModelo(Context c,String m){if(m==null||m.length()>120||!m.matches("[A-Za-z0-9._/-]+"))throw new IllegalArgumentException("Modelo inválido");c.getSharedPreferences(PREFS,0).edit().putString("model",m).apply();}
 public static void salvar(Context c,String key)throws Exception{
  if(key==null||!key.startsWith("gsk_")||key.length()<20||key.length()>256)throw new IllegalArgumentException("Groq API Key inválida");
  Cipher x=Cipher.getInstance("AES/GCM/NoPadding");x.init(Cipher.ENCRYPT_MODE,segredo());byte[] iv=x.getIV(),body=x.doFinal(key.getBytes(StandardCharsets.UTF_8)),all=new byte[iv.length+body.length];
  System.arraycopy(iv,0,all,0,iv.length);System.arraycopy(body,0,all,iv.length,body.length);File f=arquivo(c),tmp=new File(f+".tmp");
  try(FileOutputStream o=new FileOutputStream(tmp)){o.write(all);}if(f.exists()&&!f.delete())throw new IOException("Não foi possível substituir");if(!tmp.renameTo(f))throw new IOException("Não foi possível gravar");
 }
 public static String ler(Context c){File f=arquivo(c);if(!f.isFile())return null;try(FileInputStream in=new FileInputStream(f)){byte[] a=new byte[(int)f.length()];if(in.read(a)!=a.length||a.length<=12)throw new IOException();Cipher x=Cipher.getInstance("AES/GCM/NoPadding");x.init(Cipher.DECRYPT_MODE,segredo(),new GCMParameterSpec(128,Arrays.copyOfRange(a,0,12)));return new String(x.doFinal(a,12,a.length-12),StandardCharsets.UTF_8);}catch(Exception e){Log.w("CriCriGroq","Chave Groq ilegível");f.delete();return null;}}
 public static void apagar(Context c){arquivo(c).delete();c.getSharedPreferences(PREFS,0).edit().clear().apply();try{KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);k.deleteEntry(ALIAS);}catch(Exception ignored){}}
 public static void prepararJogo(Context c){try{String k=ler(c);if(k!=null)Os.setenv(ENV_KEY,k,true);else Os.unsetenv(ENV_KEY);Os.setenv(ENV_MODEL,modelo(c),true);}catch(Exception e){Log.w("CriCriGroq","Não foi possível preparar Groq");}}
 private static File arquivo(Context c){return new File(c.getNoBackupFilesDir(),FILE);}
 private static SecretKey segredo()throws Exception{KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);if(k.containsAlias(ALIAS))return ((KeyStore.SecretKeyEntry)k.getEntry(ALIAS,null)).getSecretKey();KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return g.generateKey();}
}