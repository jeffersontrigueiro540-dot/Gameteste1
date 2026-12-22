package dev.oryx.webprobe;
import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowInsets;
import android.webkit.*;

public class WebProbe extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        WebView page=new WebView(this);
        setContentView(page);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
        page.getSettings().setJavaScriptEnabled(true);
        page.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onConsoleMessage(ConsoleMessage m){
                Log.i("ClickProbe",m.message());
                return true;
            }
        });
        page.loadDataWithBaseURL(null,
          "<meta name='viewport' content='width=device-width,initial-scale=1,user-scalable=no'>"+
          "<style>*{touch-action:none;user-select:none}body{margin:0;background:#101625;color:white}"+
          "button{position:absolute;width:14vh;height:14vh;transform:translate(-50%,-50%);"+
          "border:0;border-radius:50%;background:#34445a;color:white;font-size:4vh}"+
          "#menu{width:18vw;border-radius:10px}button.on{background:#27ad7d}</style>"+
          "<button id='RT' style='left:95%;top:37%'>RT</button>"+
          "<button id='LT' style='left:11%;top:37%'>LT</button>"+
          "<button id='A' style='left:80%;top:62.5%'>A</button>"+
          "<button id='left' style='left:26%;top:50%'>L</button>"+
          "<button id='right' style='left:65.6%;top:81%'>R</button>"+
          "<button id='menu' style='left:50%;top:50%'>Menu</button>"+
          "<script>for(let n of ['pointerdown','pointerup','pointercancel','click'])"+
          "document.addEventListener(n,e=>{if(!e.isTrusted)return;"+
          "const id=e.target.id||'background';console.log(n+' '+id+' '+e.pointerType+' '+e.clientX+' '+e.clientY);"+
          "if(n=='pointerdown')e.target.classList.add('on');else e.target.classList.remove('on');"+
          "if(n=='click' && id=='menu')e.target.innerText='OK'});</script>",
          "text/html","UTF-8",null);
    }
}
