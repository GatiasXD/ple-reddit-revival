package cl.revival.reddit;

import net.ple.sdk.Response;
import org.json.JSONArray;
import org.json.JSONObject;

/** Optional local view on a reserved .invalid host. No external scripts or Reddit credentials. */
final class LivePage {
    private LivePage(){}
    static Response response()throws Exception{
        return Response.bytes(200,"text/html; charset=utf-8",HTML.getBytes("UTF-8"))
            .header("Cache-Control","no-store").header("Referrer-Policy","no-referrer")
            .header("X-Content-Type-Options","nosniff").header("X-Frame-Options","DENY")
            .header("Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; "+
                "connect-src 'self'; img-src 'self' https://*.redd.it https://*.redditmedia.com https://styles.reddit.com "+
                "https://i.reddituploads.com https://www.redditstatic.com; media-src https://*.redd.it; base-uri 'none'; frame-ancestors 'none'");
    }
    private static JSONObject author(JSONObject row)throws Exception{
        return new JSONObject().put("author",Models.text(row,"author","[deleted]"))
            .put("icon",Models.text(row,"author_icon_img",""));
    }
    static JSONObject feed(JSONArray rows,String sub,int count,boolean pending,boolean failed)throws Exception{
        JSONArray items=new JSONArray();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i).getJSONObject("data");
            String label=row.optString("link_flair_text","");
            items.put(author(row).put("id",row.getString("id")).put("title",row.getString("title"))
                .put("saved",label.startsWith("Copia ")).put("sub",row.optString("subreddit",sub))
                .put("communityIcon",row.optString("subreddit_icon")).put("score",row.optInt("score"))
                .put("text",Models.clip(Models.text(row,"selftext",""),1600)).put("n",row.optInt("num_comments"))
                .put("thumb",Media.image(row.optString("thumbnail"))).put("image",Media.poster(row))
                .put("original",Media.image(row.optString("url"))).put("video",Media.playback(row)));
        }
        return new JSONObject().put("items",items).put("count",count).put("pending",pending).put("failed",failed);
    }
    static JSONObject thread(JSONArray pair)throws Exception{
        JSONArray comments=new JSONArray();
        walk(Find.rows(pair.getJSONObject(1)),comments,0);
        return new JSONObject().put("comments",comments);
    }
    private static void walk(JSONArray list,JSONArray result,int depth)throws Exception{
        if(depth>6)return;
        for(int i=0;i<list.length();i++){
            JSONObject row=list.getJSONObject(i).getJSONObject("data");
            result.put(author(row).put("body",row.optString("body")).put("depth",depth));
            if(row.optJSONObject("replies")!=null)walk(Find.rows(row.getJSONObject("replies")),result,depth+1);
        }
    }
    private static final String HTML=
        "<!doctype html>\n"+
        "<html lang=\"es\"><head><meta charset=\"utf-8\">\n"+
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"+
        "<meta name=\"referrer\" content=\"no-referrer\"><title>Popular · Reddit Revival</title>\n"+
        "<style>\n"+
        "*{box-sizing:border-box}\n"+
        "body{font:14px/1.35 sans-serif;background:#141b24;color:#edf2fa;margin:0;word-wrap:break-word}\n"+
        "main,header{max-width:600px;margin:auto}\n"+
        "header{background:#1d2c3f;padding:11px 10px;border-bottom:2px solid #448cdc}\n"+
        "h1{font-size:18px;line-height:22px;margin:0;font-weight:600}\n"+
        "i{display:inline-block;width:8px;height:8px;border-radius:8px;background:#61d2b2;margin-right:7px;vertical-align:2px}\n"+
        "#progress,.meta,.hint{font-size:12px;color:#adbed1}\n"+
        "#progress{margin-top:3px}\n"+
        "article{background:#202b39;margin-bottom:6px;padding:9px 10px 0}\n"+
        ".meta{display:-webkit-flex;display:flex;align-items:center;-webkit-align-items:center}\n"+
        ".meta span{white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:42%}\n"+
        ".meta span:first-of-type{font-weight:bold;color:#dceaff;margin-right:8px}\n"+
        ".icon{width:21px;height:21px;flex:none;-webkit-flex:none;border-radius:50%;margin-right:4px;vertical-align:middle;background:#33465f}\n"+
        "h2{margin:8px 0;font-size:16px;line-height:1.25;font-weight:500}\n"+
        "p{font-size:14px;margin:7px 0;white-space:pre-wrap}\n"+
        ".cover,video{display:block;width:100%;height:auto;max-height:430px;object-fit:contain;background:#10161f}\n"+
        ".cover{min-height:42px}\n"+
        "a{color:#90c6ff;text-decoration:none}\n"+
        ".media{display:block;margin:0 -10px 4px}\n"+
        ".actions{padding:2px 0;border-top:1px solid #324153;color:#b9cce4;font-size:13px}\n"+
        "button{font:bold 13px sans-serif;color:#91c6ff;background:none;border:0;padding:10px 3px;min-height:40px}\n"+
        ".actions button{margin-left:12px}\n"+
        ".choice{display:inline-block;padding:6px 0;font-size:12px}\n"+
        ".reply{margin:0 0 8px;border-left:2px solid #3e6996;padding:4px 0 2px 8px;font-size:13px}\n"+
        ".reply p{margin:4px 0;font-size:13px}\n"+
        ".reply b{font-size:12px;color:#c5daf1}\n"+
        ".hint{padding:5px 0 9px}\n"+
        "#again{display:none;width:100%}\n"+
        "</style></head>\n"+
        "<body><header><h1><i></i>Popular</h1><div id=\"progress\">Cargando comunidades…</div></header>\n"+
        "<main id=\"posts\"></main><button id=\"again\">Volver a intentar</button>\n"+
        "<script>\n"+
        "(function(){\n"+
        "'use strict';\n"+
        "var main=document.getElementById('posts'), progress=document.getElementById('progress'), again=document.getElementById('again');\n"+
        "var count=1, done={}, attempts={}, cards={}, shown=0, active=true, failed=0;\n"+
        "function tag(parent,type,cls,label){\n"+
        " var n=document.createElement(type);\n"+
        " if(cls)n.className=cls;\n"+
        " if(label!==undefined)n.textContent=label;\n"+
        " parent.appendChild(n);return n;\n"+
        "}\n"+
        "function request(route,cb){\n"+
        " var x=new XMLHttpRequest(),ended=false;\n"+
        " function finish(data){if(ended)return;ended=true;cb(data);}\n"+
        " x.open('GET',route,true);x.timeout=6000;\n"+
        " x.onload=function(){var data=null;try{if(x.status===200||x.status===202)data=JSON.parse(x.responseText);}catch(ignore){}finish(data);};\n"+
        " x.onerror=x.ontimeout=function(){finish(null);};x.send();\n"+
        "}\n"+
        "function lazy(){\n"+
        " var imgs=document.querySelectorAll('[data-image]');\n"+
        " for(var i=0;i<imgs.length;i++){\n"+
        "  var e=imgs[i],r=e.getBoundingClientRect();\n"+
        "  if(r.top<window.innerHeight+160 && r.bottom>-80){\n"+
        "   var src=e.getAttribute('data-image');e.removeAttribute('data-image');\n"+
        "   if(e.tagName==='VIDEO')e.poster=src;else e.src=src;\n"+
        "  }\n"+
        " }\n"+
        "}\n"+
        "function icon(p,src,name){\n"+
        " if(!src)return;\n"+
        " var img=tag(p,'img','icon');img.alt='';img.setAttribute('data-image',src);\n"+
        " img.onerror=function(){\n"+
        "  this.onerror=this.onload=null;var badge=document.createElement('b');badge.className='icon';\n"+
        "  badge.style.cssText='text-align:center;line-height:21px;font-size:12px;color:white';\n"+
        "  badge.textContent=(name||'?').charAt(0).toUpperCase();p.replaceChild(badge,this);\n"+
        " };\n"+
        " if(src.indexOf('/icon/')===0||src.indexOf(location.protocol+'//'+location.host+'/icon/')===0)img.onload=function(){\n"+
        "  this.onload=null;if(this.naturalWidth!==48)return;\n"+
        "  setTimeout(function(){if(!active||!img.parentNode)return;var pos=img.getBoundingClientRect();\n"+
        "   if(pos.bottom>0&&pos.top<window.innerHeight)img.src=src+'?cached=1';},5000);\n"+
        " };\n"+
        "}\n"+
        "function feedback(){\n"+
        " var total=0;for(var i=0;i<count;i++)if(done[i])total++;\n"+
        " progress.textContent=total<count?'Recibiendo publicaciones · '+total+' de '+count+' comunidades':\n"+
        "  shown+' publicaciones'+(failed?' · Faltan datos':' · Carga completa');\n"+
        " again.style.display=failed?'block':'none';\n"+
        "}\n"+
        "function replies(box,id,step){\n"+
        " if(!active||box.style.display==='none')return;\n"+
        " request('/thread/'+id,function(data){\n"+
        "  if(!active||box.style.display==='none')return;\n"+
        "  if(data&&data.pending&&step<32){setTimeout(function(){replies(box,id,step+1);},1700);return;}\n"+
        "  box.textContent='';\n"+
        "  if(!data||!data.comments){tag(box,'div','hint','No se pudo cargar el hilo.');box.loaded=false;return;}\n"+
        "  if(!data.comments.length)tag(box,'div','hint','Sin comentarios archivados.');\n"+
        "  for(var i=0;i<data.comments.length;i++){\n"+
        "   var c=data.comments[i],item=tag(box,'div','reply');item.style.marginLeft=Math.min(4,c.depth)*9+'px';\n"+
        "   icon(item,c.icon,c.author);tag(item,'b','','u/'+c.author);tag(item,'p','',c.body);\n"+
        "  }\n"+
        "  box.loaded=true;lazy();\n"+
        " });\n"+
        "}\n"+
        "function article(p){\n"+
        " var old=cards[p.id];\n"+
        " if(old)return;\n"+
        " var a=tag(main,'article');cards[p.id]=a;shown++;\n"+
        " var meta=tag(a,'div','meta');icon(meta,p.communityIcon,p.sub);tag(meta,'span','','r/'+p.sub);\n"+
        " icon(meta,p.icon,p.author);tag(meta,'span','','u/'+p.author);\n"+
        " tag(a,'h2','',p.title);\n"+
        " if(p.saved)tag(a,'div','hint','Copia guardada');\n"+
        " if(p.text)tag(a,'p','',p.text);\n"+
        " if(p.video){\n"+
        "  var v=tag(a,'video');v.controls=true;v.preload='none';v.setAttribute('playsinline','');\n"+
        "  if(p.image)v.setAttribute('data-image',p.image);\n"+
        "  v.src=p.video;\n"+
        "  var alt=tag(a,'a','choice','Abrir video');alt.href=p.video;\n"+
        "  v.onerror=function(){alt.textContent='Probar en el reproductor del teléfono';};\n"+
        " }else if(p.image){\n"+
        "  var anchor=tag(a,'a','media');anchor.href=p.original||p.image;\n"+
        "  var img=tag(anchor,'img','cover');img.alt='Ver imagen';img.setAttribute('data-image',p.image);\n"+
        "  var choices=[p.original,p.thumb];\n"+
        "  img.onerror=function(){var other;while(choices.length){other=choices.shift();if(other&&other!==this.src){this.src=other;return;}}\n"+
        "    this.onerror=null;this.style.display='none';tag(anchor,'span','choice','Abrir imagen');};\n"+
        " }\n"+
        " var actions=tag(a,'div','actions');tag(actions,'span','',p.score+' pts');\n"+
        " var b=tag(actions,'button','',p.n>0?'Comentarios ('+p.n+')':'Comentarios'),box=tag(a,'div');\n"+
        " box.style.display='none';b.onclick=function(){\n"+
        "  if(box.style.display!=='none'){box.style.display='none';return;}\n"+
        "  box.style.display='block';\n"+
        "  if(!box.loaded){box.textContent='';tag(box,'div','hint','Cargando comentarios…');replies(box,p.id,0);}else lazy();\n"+
        " };\n"+
        "}\n"+
        "function page(i){\n"+
        " if(done[i]||!active)return;\n"+
        " attempts[i]=(attempts[i]||0)+1;\n"+
        " request('/feed/'+i,function(data){\n"+
        "  if(!active)return;\n"+
        "  if(data){\n"+
        "   if(i===0&&count<data.count){count=data.count;for(var j=1;j<count;j++)page(j);}\n"+
        "   for(var k=0;k<data.items.length;k++)article(data.items[k]);\n"+
        "   lazy();\n"+
        "  }\n"+
        "  if(data&&!data.pending){done[i]=true;if(data.failed)failed++;}\n"+
        "  else if(attempts[i]>=32||(!data&&attempts[i]>2)){done[i]=true;failed++;}\n"+
        "  else setTimeout(function(){page(i);},1800);\n"+
        "  feedback();\n"+
        " });\n"+
        "}\n"+
        "again.onclick=function(){attempts={};done={};failed=0;feedback();for(var i=0;i<count;i++)page(i);};\n"+
        "window.addEventListener('scroll',lazy,false);window.addEventListener('resize',lazy,false);\n"+
        "window.addEventListener('pagehide',function(){active=false;},false);\n"+
        "window.addEventListener('pageshow',function(e){if(!active){active=true;again.onclick();}},false);\n"+
        "page(0);\n"+
        "}());\n"+
        "</script></body></html>\n";
}
