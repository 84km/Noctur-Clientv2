(function(){
var $=function(s){return document.querySelector(s)},$$=function(s){return document.querySelectorAll(s)};
var cfg={},ver="1.8.9",timer;
function err(e){return String(e&&e.message||e).replace(/^Error invoking remote method '[^']+': (Error: )?/,"")}
function chip(){var a=cfg.account;$("#chipTxt").textContent=a?a.name+(a.type==="ms"?" · Microsoft":" · No premium"):"Iniciar sesión"}
function load(){return noctur.getConfig().then(function(c){cfg=c;chip();$("#ram").max=Math.max(2,Math.min(16,Math.floor(c.totalGb)));$("#ram").value=c.ram;$("#ramV").textContent=c.ram+" GB";$("#tot").textContent=Math.round(c.totalGb);$("#java").value=c.javaPath;$("#cid").value=c.clientId;$("#relay").value=c.relay||"";$("#auto").checked=c.autoConsole;$("#modSt").textContent=c.building?"Compilando…":(c.modInstalled?"Instalado":"No instalado")})}
function save(p){return noctur.setConfig(p).then(function(c){cfg=c;chip()})}
$$("nav button").forEach(function(b){b.onclick=function(){$$("nav button").forEach(function(x){x.classList.remove("on")});b.classList.add("on");$$(".page").forEach(function(p){p.classList.remove("on")});$("#p-"+b.dataset.page).classList.add("on")}});
$$("#vseg button").forEach(function(b){b.onclick=function(){$$("#vseg button").forEach(function(x){x.classList.remove("on")});b.classList.add("on");ver=b.dataset.v;drawLd()}});
var dlg=$("#dlg"),msg=$("#msg");
function openDlg(){msg.textContent="";dlg.showModal()}
$("#chip").onclick=openDlg;$("#dx").onclick=function(){dlg.close()};
$$("#tabs button").forEach(function(b){b.onclick=function(){$$("#tabs button").forEach(function(x){x.classList.remove("on")});b.classList.add("on");$$(".tab").forEach(function(t){t.classList.remove("on")});$("#t-"+b.dataset.t).classList.add("on");msg.textContent=""}});
function done(c){cfg=c;chip();dlg.close()}
$("#bMs").onclick=function(){msg.textContent="Conectando con Microsoft…";noctur.loginMicrosoft().then(done).catch(function(e){msg.textContent=err(e)})};
noctur.on("ms:code",function(d){msg.textContent="Ingresá el código "+d.code+" en "+d.url+" (ya se abrió en tu navegador)."});
$("#bOff").onclick=function(){var n=$("#nick").value.trim();if(!/^\w{3,16}$/.test(n)){msg.textContent="Usá 3 a 16 letras, números o _.";return}noctur.loginOffline(n).then(done).catch(function(e){msg.textContent=err(e)})};
$("#bOut").onclick=function(){noctur.logout().then(function(c){cfg=c;chip()})};
$("#ram").oninput=function(){$("#ramV").textContent=this.value+" GB"};
$("#ram").onchange=function(){save({ram:+this.value})};
$("#java").onchange=function(){save({javaPath:this.value})};
$("#cid").onchange=function(){save({clientId:this.value})};
$("#relay").onchange=function(){save({relay:this.value})};
$("#auto").onchange=function(){save({autoConsole:this.checked})};
$("#bOf").onclick=function(){noctur.openOf()};$("#bMods").onclick=function(){noctur.openMods()};
$("#bBuild").onclick=function(){var b=this;b.disabled=true;$("#modSt").textContent="Compilando… (mirá la consola)";noctur.buildMod().then(function(c){cfg=c;load()}).catch(function(e){$("#modSt").textContent="Falló: "+err(e)}).then(function(){b.disabled=false})};
$("#bCon").onclick=function(){noctur.openConsole()};$("#bDir").onclick=function(){noctur.openData()};
var go=$("#go"),sub=$("#sub"),pg=$("#pg"),bar=pg.firstChild;
function boostUi(){var t=$("#boost");t.classList.toggle("on",!!cfg.boost);t.setAttribute("aria-checked",cfg.boost?"true":"false");t.querySelector("b").textContent=cfg.boost?"ON":"OFF"}
$("#boost").onclick=function(){save({boost:!cfg.boost}).then(boostUi)};
function reset(){go.disabled=false;pg.style.visibility="hidden";bar.style.width="0";drawLd()}
go.onclick=function(){
 if(!cfg.account){openDlg();return}
 go.disabled=true;pg.style.visibility="visible";sub.textContent="Preparando "+ver+"…";
 noctur.launch(ver).then(function(){sub.textContent="Juego en ejecución";bar.style.width="100%"}).catch(function(e){sub.textContent=err(e);clearTimeout(timer);timer=setTimeout(reset,5000);go.disabled=false})};
noctur.on("progress",function(p){if(p.total){bar.style.width=Math.round(p.task/p.total*100)+"%"}sub.textContent="Descargando "+p.type+"…"});
noctur.on("closed",reset);
noctur.on("status",function(t){sub.textContent=t;pg.style.visibility="visible"});

/* loaders: OptiFine / Forge */
function ld(){if(ver!=="1.8.9")return ["of"];var l=(cfg.loaders&&cfg.loaders[ver])||[];return l.indexOf("of")>=0?["of"]:["forge"]}
function drawLd(){var l=ld(),f=$("#lFg"),o=$("#lOf");o.classList.toggle("on",l[0]==="of");f.classList.toggle("on",l[0]==="forge");
 f.disabled=ver!=="1.8.9";f.title=ver==="1.8.9"?"Forge":"Forge no está disponible en 1.7.10";o.title=ver==="1.8.9"?"OptiFine (con el HUD y los mods de Noctur)":"OptiFine";
 if(!go.disabled){sub.textContent="Noctur Client "+ver+" · "+(l[0]==="of"?"OptiFine":"Forge")}}
function tog(k){if(ld()[0]===k)return;noctur.setConfig({loaders:{ver:ver,list:[k]}}).then(function(c){cfg=c;drawLd()})}
$("#lOf").onclick=function(){tog("of")};$("#lFg").onclick=function(){if(ver==="1.8.9")tog("forge")};
/* tiles */
$("#tCon").onclick=function(){noctur.openConsole()};
$("#tAcc").onclick=openDlg;
/* amigos (lista local) */
var fr=[];try{fr=JSON.parse(localStorage.getItem("friends")||"[]")}catch(e){}
function drawFr(){var l=$("#frL");l.textContent="";
 if(!fr.length){var p=document.createElement("p");p.className="empty";p.style.color="#8b7bd8";p.textContent="Todavía no agregaste amigos.";l.appendChild(p);return}
 fr.forEach(function(n,i){var d=document.createElement("div");d.className="fr";var s=document.createElement("span");s.textContent=n;var b=document.createElement("button");b.textContent="\u2715";b.setAttribute("aria-label","Quitar a "+n);b.onclick=function(){fr.splice(i,1);localStorage.setItem("friends",JSON.stringify(fr));drawFr()};d.appendChild(s);d.appendChild(b);l.appendChild(d)})}
var dF=$("#dlgF");$("#bFr").onclick=function(){$("#fnick").value="";dF.showModal()};$("#fx").onclick=function(){dF.close()};
$("#fok").onclick=function(){var n=$("#fnick").value.trim();if(!/^\w{3,16}$/.test(n))return;if(fr.indexOf(n)<0)fr.push(n);localStorage.setItem("friends",JSON.stringify(fr));drawFr();dF.close()};
drawFr();
/* visor de skin: 3D (skinview3d) y, si WebGL no dibuja en esta PC, una vista 2D de respaldo */
function makeView(id,w,h,zoom,rot){
 var cv=$("#"+id),v=null,flat=false,img=null,t0=Date.now(),raf=0;
 function toFlat(){if(flat)return;flat=true;try{if(v&&v.dispose)v.dispose()}catch(e){}
  var n=document.createElement("canvas");n.id=id;n.width=w;n.height=h;n.setAttribute("aria-label",cv.getAttribute("aria-label")||"");cv.parentNode.replaceChild(n,cv);cv=n;loop()}
 function part(g,sx,sy,sw,sh,dx,dy,k){g.drawImage(img,sx,sy,sw,sh,dx*k,dy*k,sw*k,sh*k)}
 function loop(){cancelAnimationFrame(raf);if(!flat)return;
  (function f(){if(!flat)return;var g=cv.getContext("2d");g.clearRect(0,0,w,h);
   if(img&&img.complete&&img.naturalWidth){g.imageSmoothingEnabled=false;
    var k=Math.floor(Math.min(h/40,w/22)),ox=Math.round((w-16*k)/2),oy=Math.round((h-32*k)/2+Math.sin((Date.now()-t0)/600)*1.5);
    g.save();g.translate(ox,oy);var m64=img.naturalHeight>=64;
    part(g,4,20,4,12,4,20,k);part(g,m64?20:4,m64?52:20,4,12,8,20,k);
    if(m64){part(g,4,36,4,12,4,20,k);part(g,4,52,4,12,8,20,k)}
    part(g,20,20,8,12,4,8,k);if(m64)part(g,20,36,8,12,4,8,k);
    part(g,44,20,4,12,0,8,k);part(g,m64?36:44,m64?52:20,4,12,12,8,k);
    if(m64){part(g,44,36,4,12,0,8,k);part(g,52,52,4,12,12,8,k)}
    part(g,8,8,8,8,4,0,k);part(g,40,8,8,8,4,0,k);g.restore()}
   raf=requestAnimationFrame(f)})()}
 function check(){if(flat||!v)return;try{var s=document.createElement("canvas");s.width=w;s.height=h;var g=s.getContext("2d");g.drawImage(cv,0,0);
   var d=g.getImageData(0,0,w,h).data,n=0;for(var i=3;i<d.length;i+=4*7)if(d[i]>10)n++;if(n<20)toFlat()}catch(e){toFlat()}}
 return {loadSkin:function(u){
   if(!u)return;img=new Image();img.src=u;
   if(flat)return;
   if(!v&&window.skinview3d){try{v=new skinview3d.SkinViewer({canvas:cv,width:w,height:h,preserveDrawingBuffer:true});v.fov=38;v.zoom=zoom;
     v.controls.enableZoom=false;v.controls.enablePan=false;v.animation=new skinview3d.IdleAnimation();v.playerObject.rotation.y=rot;if(id==="sk3d")v.camera.rotation.x=-0.1}catch(e){v=null}}
   if(!v){toFlat();return}
   try{var r=v.loadSkin(u);if(r&&r.catch)r.catch(function(){toFlat()})}catch(e){toFlat();return}
   setTimeout(check,1400);setTimeout(check,3500)}}}
/* cosmeticos */
var CL=[["cosCape","Capa Noctur","Dragón y eclipse en violeta","cape","back"],["cosWings","Alas de ángel","Plumas rosadas","wings","back"],["cosDragon","Alas de dragón","Neón violeta del eclipse","dragonwings","back"],["cosDemon","Alas de demonio","Alas rojas de murciélago","demonwing","back"],["cosHalo","Halo eclipse","Anillo violeta sobre la cabeza","","h"],["cosSnow","Nieve","Copos a tu alrededor","","s"]];
var cosSel={},cview=null,flakes=[],snowOn=false,cimg={},cthumb={};
CL.forEach(function(c){cosSel[c[0]]=false});
function cosStore(){return cfg.cos||{}}
function cosBuild(){var l=$("#cosl");if(l.children.length)return;
 CL.forEach(function(c){var b=document.createElement("button");b.className="cc";b.id="cc_"+c[0];
  b.innerHTML=(c[4]==="o"?'<canvas width="44" height="44" id="ci_'+c[0]+'" style="width:44px;height:44px;border-radius:8px;background:#0b0b14;flex:none"></canvas>':c[3]?'<img alt="" id="ci_'+c[0]+'">':'<i>'+(c[0]==="cosHalo"?"\u25ef":"\u2744")+'</i>')+'<div><b>'+c[1]+'</b><span>'+c[2]+'</span></div><em></em>';
  b.onclick=function(){cosToggle(c[0])};l.appendChild(b);
  if(c[3])noctur.getCosmetic(c[3]).then(function(u){if(u){cimg[c[0]]=u;var im=$("#ci_"+c[0]);if(c[4]==="o"){var s=new Image();s.onload=function(){var g=im.getContext("2d");g.imageSmoothingEnabled=false;g.drawImage(s,8,8,8,8,6,2,32,32);g.drawImage(s,40,8,8,8,4,0,36,36);g.drawImage(s,20,20,8,12,13,34,18,10)};s.src=u}else if(im)im.src=u;cosDraw()}}).catch(function(){})})}
function cosToggle(k){var v=!cosSel[k];cosSel[k]=v;
 if(v){var g={cosCape:1,cosWings:1,cosDragon:1,cosDemon:1};if(g[k]){for(var x in g)if(x!==k)cosSel[x]=false}
  if(k==="cosVamp")cosSel.cosShark=false;if(k==="cosShark")cosSel.cosVamp=false}
 noctur.setConfig({cos:cosSel}).then(function(c){cfg=c;cosUi();cosLoad();skin()}).catch(function(){cosUi();cosLoad()})}
function cosUi(){var n=[];CL.forEach(function(c){var on=!!cosSel[c[0]];$("#cc_"+c[0]).classList.toggle("on",on);$("#cc_"+c[0]).lastChild.textContent=on?"EQUIPADO":"EQUIPAR";if(on)n.push(c[1])});
 $("#cName").textContent=n.length?n.join(" · "):"Sin cosméticos"}
function outfit(){return cosSel.cosVamp?"vampire":cosSel.cosShark?"shark":null}
function cosLoad(){if(!cview)return;var o=outfit();(o?noctur.getCosmetic(o):noctur.getSkin()).then(function(u){if(u)cview.loadSkin(u)}).catch(function(){});cosDraw();
 snowOn=!!cosSel.cosSnow;var c=$("#snow");c.getContext("2d").clearRect(0,0,c.width,c.height);if(snowOn)snowLoop()}
function ldImg(k){var u=cimg[k];if(!u)return null;var i=cthumb[k];if(!i||i.src!==u){i=new Image();i.src=u;i.onload=cosDraw;cthumb[k]=i}return i.complete&&i.naturalWidth?i:null}
function cosDraw(){var c=$("#cov");if(!c)return;var g=c.getContext("2d");g.clearRect(0,0,c.width,c.height);g.imageSmoothingEnabled=true;
 var cx=260,wing=cosSel.cosWings?ldImg("cosWings"):cosSel.cosDragon?ldImg("cosDragon"):cosSel.cosDemon?ldImg("cosDemon"):null;
 if(wing){var s=cosSel.cosDragon||cosSel.cosDemon?250:230;[1,-1].forEach(function(d){g.save();g.translate(cx,235);g.scale(d,1);g.drawImage(wing,10,-s+40,s,s);g.restore()})}
 if(cosSel.cosCape){var im=ldImg("cosCape");if(im){var k=im.naturalWidth/64;g.drawImage(im,k*1,k*1,k*10,k*16,cx-72,100,144,230)}}
 if(cosSel.cosHalo){g.save();g.translate(cx,42);g.scale(1,.28);for(var i=0;i<3;i++){g.beginPath();g.arc(0,0,44+i*4,0,6.283);g.strokeStyle="rgba("+(190-i*20)+",110,255,"+(.95-i*.25)+")";g.lineWidth=5-i;g.shadowColor="#b66bff";g.shadowBlur=14;g.stroke()}g.restore()}}
function cosOpen(){cosBuild();var s=cosStore();CL.forEach(function(c){cosSel[c[0]]=!!s[c[0]]});if(!cview)cview=makeView("ck3d",520,420,0.75,0.35);cosUi();cosLoad()}
var G=["..#..","#.#.#",".###.","#.#.#","..#.."];
function snowLoop(){var c=$("#snow"),x=c.getContext("2d");
 if(!flakes.length)for(var i=0;i<46;i++)flakes.push({x:Math.random()*c.width,y:Math.random()*c.height,v:.25+Math.random()*.6,s:Math.random()<.4?3:2,p:Math.random()*6.3,a:.5+Math.random()*.5});
 (function f(){if(!snowOn||!$("#p-cosmetics").classList.contains("on")){if(!snowOn)return;return setTimeout(f,300)}
  x.clearRect(0,0,c.width,c.height);
  flakes.forEach(function(k){k.y+=k.v;k.p+=.03;k.x+=Math.sin(k.p)*.35;if(k.y>c.height+10){k.y=-10;k.x=Math.random()*c.width}
   x.fillStyle="rgba(214,240,255,"+(k.a*(.7+.3*Math.sin(k.p*3)))+")";
   for(var r=0;r<5;r++)for(var q=0;q<5;q++)if(G[r][q]==="#")x.fillRect(Math.round(k.x)+q*k.s,Math.round(k.y)+r*k.s,k.s,k.s)});
  requestAnimationFrame(f)})()}
document.querySelector('[data-page="cosmetics"]').addEventListener("click",cosOpen);
/* skin 3D */
var viewer=null;
function skinName(){var a=cfg.account;$("#skN").textContent=a?a.name:"—"}
function skin(){
 if(!viewer)viewer=makeView("sk3d",260,250,0.95,0.5);
 skinName();
 ((cfg.cos&&cfg.cos.cosVamp?"vampire":cfg.cos&&cfg.cos.cosShark?"shark":null)?noctur.getCosmetic(cfg.cos.cosVamp?"vampire":"shark"):noctur.getSkin()).then(function(u){if(viewer&&u)viewer.loadSkin(u)}).catch(function(){noctur.getCosmetic("steve").then(function(u){if(viewer&&u)viewer.loadSkin(u)}).catch(function(){})})}
$("#bSk").onclick=function(){noctur.pickSkin().then(function(u){if(u&&cfg.cos&&(cfg.cos.cosVamp||cfg.cos.cosShark)){var q=Object.assign({},cfg.cos,{cosVamp:false,cosShark:false});save({cos:q})}if(u&&viewer)viewer.loadSkin(u);else skin()}).catch(function(e){alert(err(e))})};
var oldChip=chip,lastAcc="";chip=function(){oldChip();var k=cfg.account?cfg.account.type+cfg.account.name:"";if(k!==lastAcc){lastAcc=k;if(viewer)skin();else skinName()}};
load().then(function(){drawLd();skin();boostUi()});
})();