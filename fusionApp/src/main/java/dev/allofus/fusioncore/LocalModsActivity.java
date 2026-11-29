package dev.allofus.fusioncore;

import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import dev.allofus.fusioncore.tools.LocalModsManager;
import dev.allofus.fusioncore.tools.Utilities;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LocalModsActivity extends AppCompatActivity {
    private LinearLayout lista;
    private final ActivityResultLauncher<String[]> escolher =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), this::importar);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Utilities.init(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(20);root.setPadding(pad,dp(12),pad,dp(16));
        TextView title=new TextView(this);title.setText(R.string.local_mods_title);title.setTextSize(24);title.setTypeface(null,1);
        root.addView(title,new LinearLayout.LayoutParams(-1,-2));
        TextView warning=new TextView(this);warning.setText(R.string.local_mods_warning);warning.setTextSize(13);
        LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-1,-2);wp.topMargin=dp(8);root.addView(warning,wp);
        MaterialButton add=new MaterialButton(this);add.setText(R.string.local_mods_import);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=dp(12);root.addView(add,ap);
        add.setOnClickListener(v->confirmarImportacao());
        ScrollView scroll=new ScrollView(this);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1);sp.topMargin=dp(10);root.addView(scroll,sp);
        lista=new LinearLayout(this);lista.setOrientation(LinearLayout.VERTICAL);scroll.addView(lista,new ScrollView.LayoutParams(-1,-2));
        MaterialButton back=new MaterialButton(this);back.setText(R.string.local_mods_back);back.setOnClickListener(v->finish());root.addView(back,new LinearLayout.LayoutParams(-1,-2));
        setContentView(root);renderizar();
    }

    @Override protected void onResume(){super.onResume();if(lista!=null)renderizar();}

    private void confirmarImportacao(){
        new MaterialAlertDialogBuilder(this).setTitle(R.string.local_mods_warning_title).setMessage(R.string.local_mods_warning)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.local_mods_continue,(d,w)->escolher.launch(new String[]{"*/*"})).show();
    }

    private void importar(List<Uri> uris){
        if(uris==null||uris.isEmpty())return;
        new Thread(()->{
            int ok=0;List<String> erros=new ArrayList<>();
            for(Uri uri:uris)try{LocalModsManager.importDll(this,uri);ok++;}
            catch(Exception e){erros.add(uri.getLastPathSegment()+": "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}
            final int total=ok;
            runOnUiThread(()->{
                renderizar();Toast.makeText(this,getString(R.string.local_mods_imported,total),Toast.LENGTH_LONG).show();
                if(!erros.isEmpty())new MaterialAlertDialogBuilder(this).setTitle(R.string.local_mods_import_errors)
                        .setMessage(android.text.TextUtils.join("\n",erros)).setPositiveButton(android.R.string.ok,null).show();
            });
        },"kaiodev-import-dlls").start();
    }

    private void renderizar(){
        lista.removeAllViews();List<LocalModsManager.Mod> mods;
        try{mods=LocalModsManager.list(this);}catch(IOException e){erro(e);return;}
        if(mods.isEmpty()){TextView empty=new TextView(this);empty.setText(R.string.local_mods_empty);empty.setPadding(0,dp(18),0,dp(18));lista.addView(empty);return;}
        for(LocalModsManager.Mod mod:mods){
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(8),dp(8),dp(4),dp(8));
            LinearLayout text=new LinearLayout(this);text.setOrientation(LinearLayout.VERTICAL);
            TextView name=new TextView(this);name.setText(mod.name);name.setTextSize(14);name.setTypeface(null,1);text.addView(name);
            TextView status=new TextView(this);status.setText(getString(mod.enabled?R.string.local_mods_enabled:R.string.local_mods_disabled)+" • "+String.format(Locale.ROOT,"%.1f MB",mod.bytes/1048576.0));status.setTextSize(12);text.addView(status);
            row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            MaterialSwitch toggle=new MaterialSwitch(this);toggle.setChecked(mod.enabled);
            toggle.setOnCheckedChangeListener((b,checked)->{try{LocalModsManager.setEnabled(this,mod,checked);renderizar();}catch(IOException e){erro(e);renderizar();}});
            row.addView(toggle,new LinearLayout.LayoutParams(-2,-2));
            MaterialButton del=new MaterialButton(this);del.setText(R.string.local_mods_delete);del.setTextSize(11);del.setMinWidth(0);del.setInsetTop(0);del.setInsetBottom(0);
            del.setOnClickListener(v->confirmarExclusao(mod));row.addView(del,new LinearLayout.LayoutParams(-2,dp(42)));
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.bottomMargin=dp(6);lista.addView(row,rp);
        }
    }

    private void confirmarExclusao(LocalModsManager.Mod mod){
        new MaterialAlertDialogBuilder(this).setTitle(R.string.local_mods_delete_title)
                .setMessage(getString(R.string.local_mods_delete_message,mod.name))
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.local_mods_delete,(d,w)->{try{LocalModsManager.delete(this,mod);renderizar();}catch(IOException e){erro(e);}}).show();
    }
    private void erro(Exception e){
        new MaterialAlertDialogBuilder(this).setTitle(R.string.local_mods_error)
                .setMessage(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage())
                .setPositiveButton(android.R.string.ok,null).show();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}
