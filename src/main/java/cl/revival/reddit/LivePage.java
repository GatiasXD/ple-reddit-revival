package cl.revival.reddit;

import net.ple.sdk.Response;
import org.json.JSONArray;
import org.json.JSONObject;

/** Optional local view on a reserved .invalid host. No external scripts or Reddit credentials. */
final class LivePage {
    private LivePage(){}
    static Response response(java.util.List<String> names,boolean online)throws Exception{
        JSONArray subs=new JSONArray();
        for(String name:names)if(RedditRevival.validSub(name))subs.put(name);
        String page=HTML.replace("__SUBS__",subs.toString()).replace("__AVAILABLE__",online?"true":"false");
        return Response.bytes(200,"text/html; charset=utf-8",page.getBytes("UTF-8"))
            .header("Cache-Control","no-store").header("Referrer-Policy","no-referrer")
            .header("X-Content-Type-Options","nosniff").header("X-Frame-Options","DENY")
            .header("Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; "+
                "connect-src 'self'; img-src 'self' https://*.redd.it https://*.redditmedia.com https://styles.reddit.com "+
                "https://i.reddituploads.com https://www.redditstatic.com; media-src https://*.redd.it; "+
                "base-uri 'none'; frame-ancestors 'none'; form-action 'none'; object-src 'none'");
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
                .put("created",row.optLong("created_utc")).put("locked",row.optBoolean("locked")||row.optBoolean("archived"))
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
            result.put(author(row).put("body",row.optString("body")).put("depth",depth)
                .put("id",row.optString("id")).put("score",row.optInt("score")).put("created",row.optLong("created_utc")));
            if(row.optJSONObject("replies")!=null)walk(Find.rows(row.getJSONObject("replies")),result,depth+1);
        }
    }
    private static final String HTML=
        "<!DOCTYPE html>\n"+
        "<html lang=\"es\"><head><meta charset=\"UTF-8\">\n"+
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"+
        "<meta name=\"referrer\" content=\"no-referrer\">\n"+
        "<title>Popular · Reddit Revival</title>\n"+
        "<style>\n"+
        "*{box-sizing:border-box;-webkit-tap-highlight-color:rgba(110,154,188,.24)}\n"+
        "html{background:#111315;color:#f1f2f3;font:14px/1.34 Roboto,'Noto Sans',sans-serif;word-wrap:break-word}\n"+
        "body{max-width:580px;margin:auto;padding:0 0 10px}\n"+
        "header,.bar,.row,.actions,.meta,.tools,.foot{display:-webkit-flex;display:flex;-webkit-align-items:center;align-items:center}\n"+
        "a,button{font:inherit;text-decoration:none;color:#b7cfe6;background:none;border:none;cursor:pointer}\n"+
        "a:focus,button:focus,input:focus{outline:1px solid #87b7dd;outline-offset:-1px}\n"+
        "a:active,button:active{background:#3a434d}\n"+
        "header{height:44px;background:#212529;border-bottom:1px solid #383d42}\n"+
        "h1,h2,h3,p{margin:0}\n"+
        "h1{font-size:17px;line-height:1.1;font-weight:500;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}\n"+
        ".fill,h1{-webkit-flex:1;flex:1;min-width:0}\n"+
        "header a,.bar a{display:block;text-align:center;font-size:14px;line-height:42px;padding:0 10px;color:#e5e9ec}\n"+
        "header .avatar{margin-left:8px;margin-right:9px;background:#354556;border-radius:50%;width:29px;padding:0;line-height:29px;color:#c9def4}\n"+
        "svg{width:19px;height:19px;vertical-align:middle;fill:currentColor;stroke:none}\n"+
        ".bar{background:#212529;border-bottom:1px solid #33383c}\n"+
        ".bar a{-webkit-flex:1;flex:1;color:#abb6c0;line-height:34px;font-weight:500;font-size:13px;padding:0 3px}\n"+
        ".bar a.on{color:white;box-shadow:inset 0 -2px 0 #ff622f}\n"+
        "#progress,.hint,.meta,.by,.copy{color:#acb6c0;font-size:12px}\n"+
        "#progress{padding:7px 10px}\n"+
        "#again{display:none;padding:6px 10px}\n"+
        "article{background:#202327;margin-bottom:6px;padding:10px 10px 0}\n"+
        ".meta span,.by,.reply strong{white-space:nowrap;text-overflow:ellipsis;overflow:hidden}\n"+
        ".meta span{min-width:0;color:#d9e0e6;font-weight:600}\n"+
        ".meta small{font-size:12px;margin-left:5px;color:#a6b0ba;white-space:nowrap}\n"+
        ".by{line-height:17px}\n"+
        ".icon{display:inline-block;vertical-align:middle;border-radius:50%;width:17px;height:17px;margin-right:5px;background:#445468;-webkit-flex:none;flex:none}\n"+
        ".headicon .icon{width:28px;height:28px;margin-right:8px}\n"+
        "h2{font-size:16px;line-height:1.23;font-weight:500;padding:8px 0;color:#f4f6f7}\n"+
        "p{font-size:14px;line-height:1.36;white-space:pre-wrap;margin:0 0 10px}\n"+
        "p.summary{overflow:hidden;display:-webkit-box;-webkit-line-clamp:4;-webkit-box-orient:vertical;max-height:5.44em}\n"+
        "a.media{display:block;margin:0 -10px 4px}\n"+
        ".cover,video{width:100%;height:auto;max-height:420px;object-fit:contain;background:#14171b;display:block}\n"+
        ".cover{min-height:48px}\n"+
        ".choice{display:block;font-size:12px;line-height:32px}\n"+
        ".actions{border-top:1px solid #363a3f;min-height:38px;color:#c2c8cf;font-size:12px}\n"+
        ".actions a,.points{display:block;text-align:center;font-size:12px;font-weight:500;-webkit-flex:1;flex:1;line-height:38px;color:#c2c8cf;white-space:nowrap}\n"+
        ".actions a+a,.points+a{border-left:1px solid #363a3f}\n"+
        ".actions svg,.tools svg{width:15px;height:15px;margin:0 3px 2px}\n"+
        ".actions a:last-child{color:#c8dcf0}\n"+
        ".hint{padding:7px 0 11px}.copy{color:#e3b168;padding-bottom:4px}\n"+
        "#thread{padding-bottom:45px;background:#1b1e22}\n"+
        "#thread article{margin-bottom:0;padding-bottom:2px}\n"+
        "#thread .actions{margin:0 -10px}\n"+
        "#replies{padding:3px 10px}\n"+
        ".reply{padding:10px 0 1px;border-bottom:1px solid #33373d}\n"+
        ".reply.nested{border-left:2px solid #545d69;padding-left:8px}\n"+
        ".reply p{margin:5px 0;color:#edf0f3}\n"+
        ".reply strong{color:#c7d9ea;font-size:12px}\n"+
        ".reply small{margin-left:5px;color:#a7adb4;white-space:nowrap}\n"+
        ".tools{-webkit-justify-content:flex-end;justify-content:flex-end;font-weight:500;color:#adb7c1;font-size:12px}\n"+
        ".tools a{padding:9px 8px;color:#c5d4e4;margin-right:7px}.tools span{color:#b6bdc8;border-left:1px solid #3e444b;padding:0 7px}\n"+
        ".foot{position:fixed;bottom:0;width:100%;max-width:580px;background:#30353b;padding:6px 8px;border-top:1px solid #43484c}\n"+
        ".foot a{display:block;width:100%;line-height:34px;background:#272c31;color:#b6bec9;padding:0 9px;border-radius:3px}\n"+
        ".foot svg{float:right;margin-top:7px}\n"+
        ".panel{background:#202327;padding:11px 12px 16px;border-bottom:1px solid #30353b}\n"+
        ".panel p{font-size:13px;color:#c4cdd4;margin:6px 0 14px}\n"+
        ".panel .option{display:block;font-size:14px;padding:11px 3px;border-bottom:1px solid #373d42}\n"+
        ".panel .option svg{margin-right:8px}\n"+
        ".cta{display:block;background:#1479c6;color:white;text-align:center;font-weight:600;padding:10px 4px;border-radius:3px;margin:10px 0}\n"+
        ".cta:active{background:#1263a0}\n"+
        "label{display:block;color:#c5d5e6;font-size:13px;margin-bottom:4px}\n"+
        ".field{font-size:16px;border-bottom:2px solid #6c9dca;background:#16191d;padding:6px 5px}\n"+
        "input{color:white;background:none;padding:3px 2px;font:inherit;border:none;min-width:0}\n"+
        "#chips{padding:4px 0 8px}\n"+
        "#chips button{font-size:12px;padding:7px 5px;max-width:100%;overflow:hidden;text-overflow:ellipsis}\n"+
        "#kind button{width:50%;height:37px;border:1px solid #525c65;color:#afb9c4}\n"+
        "#kind button.chosen{color:white;background:#32455b;border-color:#6b9eca}\n"+
        "#invalid{font-size:12px;color:#ffc198}\n"+
        "#continue[aria-disabled=true]{background:#41484d;color:#bac0c6}\n"+
        "[hidden]{display:none!important}\n"+
        "</style></head>\n"+
        "<body>\n"+
        "<header>\n"+
        "<a href=\"#cuenta\" class=\"avatar\" id=\"account\" aria-label=\"Cuenta de Reddit\"><svg viewBox=\"0 0 24 24\"><path d=\"M12 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8M4 21v-3c0-6 16-6 16 0v3z\"/></svg></a>\n"+
        "<a href=\"#\" id=\"back\" hidden aria-label=\"Volver\"><svg viewBox=\"0 0 24 24\"><path d=\"M19 11H6l6-6-1.5-1.5L2 12l8.5 8.5L12 19l-6-6h13z\"/></svg></a>\n"+
        "<h1 id=\"title\">Popular</h1>\n"+
        "<a href=\"#publicar\" id=\"write\" aria-label=\"Crear publicación\"><svg viewBox=\"0 0 24 24\"><path d=\"M3 17v4h4L19 9l-4-4zM16 4l4 4 2-2q1-1 0-2l-2-2q-1-1-2 0z\"/></svg></a>\n"+
        "</header>\n"+
        "<section id=\"feed\">\n"+
        "<nav class=\"bar\"><a href=\"#\" class=\"on\">Popular</a><a href=\"#publicar\">Publicar</a><a href=\"#cuenta\">Cuenta</a></nav>\n"+
        "<div class=\"row\"><div class=\"fill\" id=\"progress\">Cargando comunidades…</div><button id=\"again\">Reintentar</button></div>\n"+
        "<main id=\"posts\"></main>\n"+
        "</section>\n"+
        "<section id=\"thread\" hidden>\n"+
        "<div id=\"onepost\"></div><div id=\"replies\"></div>\n"+
        "<div class=\"foot\"><a id=\"comment\" target=\"_self\">Añade un comentario<svg viewBox=\"0 0 24 24\"><path d=\"M3 3l19 9L3 21v-7l12-2-12-2z\"/></svg></a></div>\n"+
        "</section>\n"+
        "<section class=\"panel\" id=\"profile\" hidden>\n"+
        "<h2>Cuenta de Reddit</h2>\n"+
        "<p>Usa tu cuenta para comentar y publicar. Reddit te pedirá que inicies sesión en su página oficial.</p>\n"+
        "<a class=\"cta\" id=\"login\" href=\"https://www.reddit.com/login/\" target=\"_self\" rel=\"noreferrer\">Iniciar sesión en Reddit</a>\n"+
        "<a class=\"option\" id=\"prefs\" href=\"https://old.reddit.com/prefs/\" target=\"_self\" rel=\"noreferrer\">Mi cuenta en Reddit</a>\n"+
        "<a class=\"option\" href=\"#publicar\">Crear publicación</a>\n"+
        "<div class=\"hint\">Vuelve con Atrás. Solo Reddit confirma los envíos. El lector sigue en modo invitado.</div>\n"+
        "</section>\n"+
        "<section class=\"panel\" id=\"compose\" hidden>\n"+
        "<label for=\"sub\">Comunidad</label>\n"+
        "<div class=\"field row\"><span>r/</span><input class=\"fill\" id=\"sub\" maxlength=\"35\" autocomplete=\"off\" autocapitalize=\"none\" spellcheck=\"false\" placeholder=\"comunidad\"></div>\n"+
        "<div id=\"chips\"></div><div class=\"row\" id=\"kind\"><button id=\"text\" class=\"chosen\">Texto</button><button id=\"link\">Enlace</button></div>\n"+
        "<div id=\"invalid\" role=\"alert\"></div>\n"+
        "<a class=\"cta\" id=\"continue\" target=\"_self\" rel=\"noreferrer\">Crear publicación</a>\n"+
        "<div class=\"hint\">Escribe el título y el contenido en Reddit. Revisa las reglas de la comunidad antes de pulsar «Submit».</div>\n"+
        "<a class=\"option\" href=\"#cuenta\">Iniciar sesión</a>\n"+
        "</section>\n"+
        "<noscript>Activa JavaScript para cargar la lista. <a href=\"https://old.reddit.com/submit\">Publicar en Reddit</a></noscript>\n"+
        "<script>\n"+
        "(function(){\n"+
        "'use strict';\n"+
        "var subs=__SUBS__, online=__AVAILABLE__;\n"+
        "function el(id){return document.getElementById(id);}\n"+
        "var main=el('posts'),progress=el('progress'),again=el('again');\n"+
        "var count=subs.length,done={},attempts={},cards=Object.create(null),shown=0,active=true,failed=0,started=false;\n"+
        "var current='',threadSeq=0,feedY=0,format='text', lastSub='',cycle=0;\n"+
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
        "  if(e.offsetWidth>0&&r.top<window.innerHeight+160 && r.bottom>-80){\n"+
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
        "\n"+
        "function community(name){return /^[a-zA-Z0-9_]{1,32}$/.test(name)&&!/^(all|popular|friends|mod|random|randnsfw)$/i.test(name);}\n"+
        "function validId(id){return typeof id==='string'&&/^[a-z0-9]{1,18}$/.test(id);}\n"+
        "function web(a,url){\n"+
        " a.href=url;a.setAttribute('target','_self');a.setAttribute('rel','noreferrer');return a;\n"+
        "}\n"+
        "function discussion(p,comment){\n"+
        " var url='https://old.reddit.com/r/'+p.sub+'/comments/'+p.id+'/';\n"+
        " return validId(comment)?url+'_/'+comment+'/?context=1':url;\n"+
        "}\n"+
        "function age(t){\n"+
        " var s=Math.floor(new Date().getTime()/1000-t);\n"+
        " if(!t||s<0)return '';\n"+
        " if(s<60)return 'ahora';\n"+
        " return s<3600?Math.floor(s/60)+' min':s<86400?Math.floor(s/3600)+' h':Math.floor(s/86400)+' d';\n"+
        "}\n"+
        "function points(n){return n>9999?Math.floor(n/1000)+'k':String(n||0);}\n"+
        "function symbol(p,shape){\n"+
        " var ns='http://www.w3.org/2000/svg',svg=document.createElementNS(ns,'svg'),path=document.createElementNS(ns,'path');\n"+
        " svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('aria-hidden','true');\n"+
        " path.setAttribute('d',shape);svg.appendChild(path);p.appendChild(svg);\n"+
        "}\n"+
        "function actions(a,p,detail){\n"+
        " var line=tag(a,'div','actions'),pts=tag(line,'span','points');\n"+
        " symbol(pts,'M12 3L2 13h6v8h8v-8h6z');pts.appendChild(document.createTextNode(points(p.score)));\n"+
        " symbol(pts,'M12 21L2 11h6V3h8v8h6z');\n"+
        " var b=tag(line,'a','count');\n"+
        " symbol(b,'M3 3h18v14H9l-6 5z');\n"+
        " b.appendChild(document.createTextNode(points(p.n)));\n"+
        " b.setAttribute('aria-label','Ver '+p.n+' comentarios');\n"+
        " b.href='#hilo/'+p.id;\n"+
        " if(detail)b.onclick=function(ev){ev.preventDefault();el('replies').scrollIntoView(true);};\n"+
        " web(tag(line,'a','add',p.locked?'Ver hilo':'Comentar'),discussion(p));\n"+
        "}\n"+
        "function post(parent,p,detail){\n"+
        " var a=tag(parent,'article'),row=tag(a,'div','row');\n"+
        " icon(tag(row,'div','headicon'),p.communityIcon,p.sub);\n"+
        " var inf=tag(row,'div','fill'),m=tag(inf,'div','meta');\n"+
        " tag(m,'span','','r/'+p.sub);if(p.created)tag(m,'small','','· '+age(p.created));\n"+
        " var by=tag(inf,'div','by');\n"+
        " if(p.author&&p.author!=='[deleted]'&&p.author!=='[no disponible]'){\n"+
        "  icon(by,p.icon,p.author);by.appendChild(document.createTextNode('u/'+p.author));\n"+
        " }else by.textContent='Autor eliminado';\n"+
        " var t=tag(a,'h2','',p.title);\n"+
        " if(!detail)t.onclick=function(){location.hash='hilo/'+p.id;};\n"+
        " if(p.saved)tag(a,'div','copy','Copia guardada');\n"+
        " if(p.text)tag(a,'p',detail?'':'summary',p.text);\n"+
        " if(p.video){\n"+
        "  var v=tag(a,'video');v.controls=true;v.preload='none';v.setAttribute('playsinline','');\n"+
        "  if(p.image)v.setAttribute('data-image',p.image);\n"+
        "  v.src=p.video;\n"+
        "  var alt=web(tag(a,'a','choice','Abrir video'),p.video);\n"+
        "  v.onerror=function(){alt.textContent='Abrir video en Reddit';web(alt,discussion(p));};\n"+
        " }else if(p.image){\n"+
        "  var anchor=web(tag(a,'a','media'),p.original||p.image);\n"+
        "  var img=tag(anchor,'img','cover');img.alt='Ver imagen';img.setAttribute('data-image',p.image);\n"+
        "  var choices=[p.original,p.thumb];\n"+
        "  img.onerror=function(){var other;while(choices.length){other=choices.shift();if(other&&other!==this.src){this.src=other;return;}}\n"+
        "    this.onerror=null;this.style.display='none';tag(anchor,'span','choice','Abrir imagen');};\n"+
        " }\n"+
        " actions(a,p,detail);\n"+
        " return a;\n"+
        "}\n"+
        "function feedback(){\n"+
        " var total=0;for(var i=0;i<count;i++)if(done[i])total++;\n"+
        " progress.textContent=total<count?'Cargando · '+total+' de '+count+' comunidades':\n"+
        "  shown+' publicaciones'+(failed?' · Faltan datos':'');\n"+
        " again.style.display=failed&&total===count?'block':'none';\n"+
        "}\n"+
        "function replies(p,step,seq){\n"+
        " if(!active||seq!==threadSeq)return;\n"+
        " var box=el('replies');\n"+
        " request('/thread/'+p.id,function(data){\n"+
        "  if(!active||seq!==threadSeq)return;\n"+
        "  if(data&&data.pending&&step<32){setTimeout(function(){replies(p,step+1,seq);},1700);return;}\n"+
        "  box.textContent='';\n"+
        "  if(!data||!data.comments){\n"+
        "   tag(box,'div','hint','No se pudo cargar la conversación.');\n"+
        "   web(tag(box,'a','choice','Ver el hilo en Reddit'),discussion(p));return;\n"+
        "  }\n"+
        "  if(!data.comments.length)tag(box,'div','hint','Sin comentarios archivados.');\n"+
        "  for(var i=0;i<data.comments.length;i++){\n"+
        "   var c=data.comments[i],item=tag(box,'div','reply'+(c.depth?' nested':''));\n"+
        "   item.style.marginLeft=Math.max(0,Math.min(3,c.depth-1))*9+'px';\n"+
        "   var meta=tag(item,'div','row');icon(meta,c.icon,c.author);\n"+
        "   tag(meta,'strong','',c.author);if(c.created)tag(meta,'small','','· '+age(c.created));\n"+
        "   tag(item,'p','',c.body);\n"+
        "   var tools=tag(item,'div','tools');\n"+
        "   if(validId(c.id))web(tag(tools,'a','respond',p.locked?'Ver en Reddit':'Responder'),discussion(p,c.id));\n"+
        "   var score=tag(tools,'span');symbol(score,'M12 3L2 13h6v8h8v-8h6z');\n"+
        "   score.appendChild(document.createTextNode(points(c.score)));symbol(score,'M12 21L2 11h6V3h8v8h6z');\n"+
        "  }\n"+
        "  lazy();\n"+
        " });\n"+
        "}\n"+
        "function thread(p){\n"+
        " el('comment').parentNode.hidden=false;\n"+
        " el('onepost').textContent='';post(el('onepost'),p,true);\n"+
        " el('replies').textContent='';tag(el('replies'),'div','hint','Cargando comentarios…');\n"+
        " var a=web(el('comment'),discussion(p));\n"+
        " a.firstChild.nodeValue=p.locked?'Ver hilo en Reddit':'Añade un comentario';\n"+
        " el('write').href='#publicar/'+p.sub;\n"+
        " replies(p,0,threadSeq);\n"+
        "}\n"+
        "function page(i,gen){\n"+
        " if(done[i]||!active||gen!==cycle)return;\n"+
        " attempts[i]=(attempts[i]||0)+1;\n"+
        " request('/feed/'+i,function(data){\n"+
        "  if(!active||gen!==cycle)return;\n"+
        "  if(data&&data.items){\n"+
        "   for(var k=0;k<data.items.length;k++){\n"+
        "    var p=data.items[k];if(!validId(p.id)||!community(p.sub)||cards[p.id])continue;\n"+
        "    cards[p.id]=p;shown++;post(main,p,false);\n"+
        "    if(current==='hilo/'+p.id)thread(p);\n"+
        "   }\n"+
        "   lazy();\n"+
        "  }\n"+
        "  if(data&&!data.pending){done[i]=true;if(data.failed)failed++;}\n"+
        "  else if(attempts[i]>=32||(!data&&attempts[i]>2)){done[i]=true;failed++;}\n"+
        "  else setTimeout(function(){page(i,gen);},1800);\n"+
        "  feedback();\n"+
        "  if(current.indexOf('hilo/')===0&&!cards[current.split('/')[1]]){\n"+
        "   for(var j=0;j<count;j++)if(!done[j])return;\n"+
        "   el('replies').textContent='Este hilo ya no está en la portada. Vuelve a Popular.';el('comment').parentNode.hidden=true;\n"+
        "  }\n"+
        " });\n"+
        "}\n"+
        "function load(){\n"+
        " started=true;cycle++;attempts={};done={};failed=0;\n"+
        " if(!online){progress.textContent='Desactiva Redlisten y la prueba sin conexión para ver Popular.';return;}\n"+
        " feedback();for(var i=0;i<count;i++)page(i,cycle);\n"+
        "}\n"+
        "function destination(){\n"+
        " var sub=el('sub').value.replace(/^\\s+|\\s+$/g,'').replace(/^\\/?r\\//i,''),a=el('continue');\n"+
        " el('invalid').textContent='';el('text').className=format==='text'?'chosen':'';el('link').className=format==='link'?'chosen':'';\n"+
        " if(!community(sub)){\n"+
        "  a.removeAttribute('href');a.setAttribute('aria-disabled','true');a.textContent='Elige una comunidad';\n"+
        "  if(sub)el('invalid').textContent='Usa el nombre de una comunidad, sin espacios.';return;\n"+
        " }\n"+
        " lastSub=sub;a.removeAttribute('aria-disabled');a.textContent=format==='text'?'Crear publicación de texto':'Compartir enlace';\n"+
        " web(a,'https://old.reddit.com/r/'+sub+'/submit?selftext='+(format==='text'?'true':'false'));\n"+
        "}\n"+
        "function pick(name){el('sub').value=name;destination();}\n"+
        "function choose(name){var chip=tag(el('chips'),'button','','r/'+name);chip.onclick=function(){pick(name);};}\n"+
        "function show(){\n"+
        " var route=location.hash.slice(1),next='feed',title='Popular',parts=route.split('/'),isThread=false;\n"+
        " if(!current&&!el('feed').hidden)feedY=window.pageYOffset;\n"+
        " var vids=document.querySelectorAll('video');for(var i=0;i<vids.length;i++)vids[i].pause();\n"+
        " threadSeq++;el('write').href='#publicar';\n"+
        " if(route==='cuenta'){next='profile';title='Mi cuenta';}\n"+
        " else if(parts[0]==='publicar'){\n"+
        "  next='compose';title='Crear publicación';pick(parts[1]&&community(parts[1])?parts[1]:lastSub||'');\n"+
        " }else if(parts[0]==='hilo'&&validId(parts[1])){\n"+
        "  next='thread';title='Comentarios';isThread=true;\n"+
        " }else route='';\n"+
        " current=route;\n"+
        " var ids=['profile','compose','feed','thread'];\n"+
        " for(i=0;i<ids.length;i++)el(ids[i]).hidden=ids[i]!==next;\n"+
        " el('title').textContent=title;document.title=title+' · Reddit Revival';\n"+
        " el('account').hidden=!!route;el('back').hidden=!route;el('write').hidden=next==='compose';\n"+
        " el('onepost').textContent='';el('replies').textContent='';\n"+
        " if(isThread){\n"+
        "  el('comment').parentNode.hidden=!cards[parts[1]];\n"+
        "  if(cards[parts[1]])thread(cards[parts[1]]);\n"+
        "  else{el('replies').textContent='Buscando el hilo…';started=false;}\n"+
        " }\n"+
        " if((!route||isThread)&&!started)load();\n"+
        " window.scrollTo(0,route?0:feedY);lazy();\n"+
        "}\n"+
        "el('sub').oninput=destination;\n"+
        "el('text').onclick=function(){format='text';destination();};\n"+
        "el('link').onclick=function(){format='link';destination();};\n"+
        "for(var i=0;i<subs.length;i++)choose(subs[i]);\n"+
        "again.onclick=load;\n"+
        "window.addEventListener('scroll',lazy,false);window.addEventListener('resize',lazy,false);\n"+
        "window.addEventListener('hashchange',show,false);\n"+
        "window.addEventListener('pagehide',function(){active=false;cycle++;threadSeq++;},false);\n"+
        "window.addEventListener('pageshow',function(){if(!active){active=true;started=false;show();}},false);\n"+
        "show();\n"+
        "}());\n"+
        "</script></body></html>\n";
}
