using System;
using System.Collections.Generic;
using System.Linq;
using System.Net.Http;
using System.Text;
using System.Text.Json;
using System.Threading.Tasks;
using BepInEx;
using BepInEx.Logging;
using BepInEx.Unity.IL2CPP;
using HarmonyLib;

namespace CriCriMods.IADetective {
[BepInPlugin("br.com.cricribr.iadetective","CriCri IA Detective","0.1.0")]
public sealed class Plugin : BasePlugin {
 internal static ManualLogSource Registro;
 internal static readonly List<string> Mensagens=new List<string>();
 internal static string Chave,Modelo;
 private Harmony harmony;
 public override void Load(){
  Registro=Log;Chave=Environment.GetEnvironmentVariable("CRICRI_GROQ_KEY");Modelo=Environment.GetEnvironmentVariable("CRICRI_GROQ_MODEL")??"openai/gpt-oss-20b";
  harmony=new Harmony("br.com.cricribr.iadetective");Instalar();
  Log.LogInfo("IA Detective iniciado; Groq "+(String.IsNullOrEmpty(Chave)?"não configurada":"configurada")+"; modelo "+Modelo);
 }
 private void Instalar(){
  var chat=AccessTools.TypeByName("ChatController");
  if(chat!=null)foreach(var m in AccessTools.GetDeclaredMethods(chat).Where(x=>x.Name=="AddChat"||x.Name=="AddChatNote"))try{harmony.Patch(m,postfix:new HarmonyMethod(typeof(Plugin),nameof(ChatVisivel)));}catch(Exception e){Log.LogWarning("Hook chat: "+e.GetType().Name);}
  var meeting=AccessTools.TypeByName("MeetingHud");
  if(meeting!=null)foreach(var m in AccessTools.GetDeclaredMethods(meeting).Where(x=>x.Name=="VotingComplete"||x.Name=="Close"||x.Name=="OnDestroy"))try{harmony.Patch(m,postfix:new HarmonyMethod(typeof(Plugin),nameof(FimDaReuniao)));}catch(Exception e){Log.LogWarning("Hook reunião: "+e.GetType().Name);}
 }
 // Executa depois do método de renderização do chat público; não inspeciona voz ou mensagens privadas.
 private static void ChatVisivel(object[] __args){
  try{foreach(var a in __args){if(a==null)continue;var t=a.ToString();if(String.IsNullOrWhiteSpace(t)||t.Length>600)continue;lock(Mensagens){if(Mensagens.Count==0||Mensagens[Mensagens.Count-1]!=t)Mensagens.Add(t);if(Mensagens.Count>250)Mensagens.RemoveAt(0);}}}
  catch(Exception e){Registro.LogDebug("Captura do chat visível: "+e.GetType().Name);}
 }
 private static void FimDaReuniao(){
  List<string> copia;lock(Mensagens){copia=Mensagens.ToList();Mensagens.Clear();}
  if(copia.Count==0)return;
  if(String.IsNullOrWhiteSpace(Chave)){Registro.LogWarning("Configure a Groq API Key no launcher para analisar a reunião.");return;}
  _=Analisar(copia);
 }
 private static async Task Analisar(List<string> msgs){
  try{
   using(var http=new HttpClient()){
    http.Timeout=TimeSpan.FromSeconds(40);http.DefaultRequestHeaders.Authorization=new System.Net.Http.Headers.AuthenticationHeaderValue("Bearer",Chave);
    var prompt="Analise apenas as mensagens públicas visíveis abaixo de uma reunião de Among Us. Separe fatos, contradições e perguntas úteis. Não invente nomes ou eventos e não declare culpa sem evidência. Suspeitas são estimativas, nunca certeza. Responda em português brasileiro.\n"+String.Join("\n",msgs);
    var payload=new{model=Modelo,messages=new[]{new{role="user",content=prompt}},temperature=0.2,max_tokens=900};
    using(var body=new StringContent(JsonSerializer.Serialize(payload),Encoding.UTF8,"application/json"))
    using(var res=await http.PostAsync("https://api.groq.com/openai/v1/chat/completions",body)){
     var raw=await res.Content.ReadAsStringAsync();if(!res.IsSuccessStatusCode){Registro.LogWarning("Groq HTTP "+(int)res.StatusCode+"; confira a chave/modelo.");return;}
     using(var doc=JsonDocument.Parse(raw)){var answer=doc.RootElement.GetProperty("choices")[0].GetProperty("message").GetProperty("content").GetString();Registro.LogInfo("[IA Detective] Análise da reunião:\n"+answer);}
    }
   }
  }catch(Exception e){Registro.LogWarning("Falha na análise Groq: "+e.GetType().Name);}
 }
}
}