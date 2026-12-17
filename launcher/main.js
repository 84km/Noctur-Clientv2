const {app,BrowserWindow,ipcMain,shell,dialog}=require('electron');
const path=require('path'),fs=require('fs'),os=require('os'),crypto=require('crypto');
const {spawn,spawnSync}=require('child_process');
const {Readable}=require('stream');
const {pipeline}=require('stream/promises');
const AdmZip=require('adm-zip');
const extractZip=require('extract-zip');
const {Client}=require('minecraft-launcher-core');

const root=path.join(app.getPath('appData'),'.noctur');
const cfgFile=path.join(root,'config.json'),logFile=path.join(root,'logs','latest.log');
const BASE='https://login.microsoftonline.com/consumers/oauth2/v2.0/',SCOPE='XboxLive.signin offline_access';
/* Login con ventana de Microsoft (como Lunar): usa el flujo clasico de escritorio de live.com */
const LIVE_CID='00000000402b5328',LIVE_REDIR='https://login.live.com/oauth20_desktop.srf',LIVE_SCOPE='service::user.auth.xboxlive.com::MBI_SSL';
const FORGE={'1.8.9':'1.8.9-11.15.1.2318-1.8.9','1.7.10':'1.7.10-10.13.4.1614-1.7.10'};
const RUNTIME_ALL='https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json';
const IS_WIN=process.platform==='win32';
let win,con,conReady=false,history=[],running=false,building=false;
const MODVER='0.4.22';
let cfg={ram:4,javaPath:'',clientId:'',relay:'',autoConsole:true,forgeMode:true,boost:false,loaders:{'1.8.9':['forge'],'1.7.10':['of']},modTried:false,account:null};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));

/* ---------- configuracion y log ---------- */
function load(){try{cfg={...cfg,...JSON.parse(fs.readFileSync(cfgFile,'utf8'))}}catch(e){}}
function save(){try{fs.mkdirSync(root,{recursive:true});fs.writeFileSync(cfgFile,JSON.stringify(cfg,null,2))}catch(e){}}
const instDir=v=>path.join(root,'instances',v);
// Pantalla de carga de Forge con el logo de Noctur y barras violetas
function setupSplash(game){
 // La pantalla de carga la dibuja NocturSplash.jar (coremod); se apaga la de Forge para que no se superponga
 try{if(fs.existsSync(path.join(game,'mods')))fs.copyFileSync(path.join(__dirname,'splash','NocturSplash.jar'),path.join(game,'mods','NocturSplash.jar'))}catch(e){log('No se pudo agregar la pantalla de carga: '+e.message,'WARN')}
 const cd=path.join(game,'config');fs.mkdirSync(cd,{recursive:true});const f=path.join(cd,'splash.properties');
 const want={enabled:'false'};
 const old=new Set(['background','font','barBorder','bar','barBackground','backgroundColor','fontColor','barBorderColor','barColor','barBackgroundColor']);
 let lines=[];try{lines=fs.readFileSync(f,'utf8').split(/\r?\n/)}catch(e){}
 const seen={};
 lines=lines.map(l=>{const m=l.match(/^\s*([A-Za-z0-9_]+)\s*=/);if(!m)return l;const k=m[1];
  if(want[k]!==undefined){seen[k]=1;return k+'='+want[k]}
  if(old.has(k))return null;return l}).filter(l=>l!==null);
 for(const k in want)if(!seen[k])lines.push(k+'='+want[k]);
 fs.writeFileSync(f,lines.filter((l,i,a)=>l!==''||i<a.length-1).join('\n')+'\n')}
function modJar(){const md=path.join(instDir('1.8.9'),'mods');try{const f=fs.readdirSync(md).find(x=>/^NocturClient.*\.jar$/i.test(x));return f?path.join(md,f):null}catch(e){return null}}
function pub(){const a=cfg.account;return {ram:cfg.ram,javaPath:cfg.javaPath,clientId:cfg.clientId,relay:cfg.relay||'',autoConsole:cfg.autoConsole,forgeMode:cfg.forgeMode,cos:cfg.cos||{},boost:!!cfg.boost,loaders:loadersAll(),
 account:a?{type:a.type,name:a.name,uuid:a.uuid}:null,totalGb:os.totalmem()/2**30,modInstalled:!!modJar()&&cfg.modBuilt===MODVER,building}}
function log(m,t='INFO'){String(m).split(/\r?\n/).filter(Boolean).forEach(x=>{
 const line=`[${new Date().toTimeString().slice(0,8)}] [${t}] ${x}`;history.push(line);if(history.length>8000)history.shift();
 try{fs.appendFileSync(logFile,line+'\n')}catch(e){}
 if(conReady&&con&&!con.isDestroyed())con.webContents.send('line',line)})}
function status(t){try{if(win&&!win.isDestroyed())win.webContents.send('status',t)}catch(e){}}
process.on('uncaughtException',e=>{log('Error inesperado: '+(e&&e.stack||e),'ERROR')});
process.on('unhandledRejection',e=>{log('Error inesperado: '+(e&&e.stack||e),'ERROR')});

function openConsole(){
 if(con&&!con.isDestroyed()){con.show();return}
 conReady=false;
 con=new BrowserWindow({width:940,height:560,title:'Noctur Client — Consola',backgroundColor:'#07040d',autoHideMenuBar:true,icon:path.join(__dirname,'icon.png'),webPreferences:{preload:path.join(__dirname,'preload.js')}});
 con.setMenu(null);con.loadFile('console.html')}

/* ---------- utilidades de red y archivos ---------- */
async function getJson(url){const r=await fetch(url);if(!r.ok)throw new Error(`${url} respondio HTTP ${r.status}`);return r.json()}
async function download(url,dest,label,tries=3){
 fs.mkdirSync(path.dirname(dest),{recursive:true});
 for(let i=1;i<=tries;i++){
  try{
   const r=await fetch(url,{redirect:'follow'});
   if(!r.ok)throw new Error('HTTP '+r.status);
   const total=+r.headers.get('content-length')||0;let got=0,next=10;const tmp=dest+'.part';
   const src=Readable.fromWeb(r.body);
   src.on('data',c=>{got+=c.length;if(label&&total){const p=Math.floor(got/total*100);if(p>=next){log(`${label}: ${p}%`);status(`${label} ${p}%`);next=p+10}}});
   await pipeline(src,fs.createWriteStream(tmp));
   fs.renameSync(tmp,dest);return dest}
  catch(e){log(`Fallo al descargar ${url} (intento ${i}/${tries}): ${e.message}`,'WARN');if(i===tries)throw new Error(`No se pudo descargar ${label||url} (${e.message}). Revisa tu conexion, el antivirus o el firewall.`);await sleep(1500*i)}}}
async function pool(items,n,fn){let i=0;await Promise.all(Array.from({length:n},async()=>{while(i<items.length){const k=i++;await fn(items[k],k)}}))}
function findFile(dir,rel,depth=4){
 try{for(const e of fs.readdirSync(dir,{withFileTypes:true})){const p=path.join(dir,e.name);
  if(e.isFile()&&p.replace(/\\/g,'/').endsWith('/'+rel))return p;
  if(e.isDirectory()&&depth>0){const f=findFile(p,rel,depth-1);if(f)return f}}}catch(e){}
 return null}
function copyDir(from,to){fs.mkdirSync(to,{recursive:true});for(const e of fs.readdirSync(from,{withFileTypes:true})){
 const a=path.join(from,e.name),b=path.join(to,e.name);if(e.isDirectory())copyDir(a,b);else fs.writeFileSync(b,fs.readFileSync(a))}}
const javaExe=IS_WIN?'bin/java.exe':'bin/java';

/* ---------- Java 8 (Forge 1.8.9 y 1.7.10 NO funcionan con Java 9 o mas nuevo) ---------- */
function javaMajor(bin){
 try{const r=spawnSync(bin,['-version'],{encoding:'utf8',timeout:20000,windowsHide:true});if(r.error)return null;
  const m=((r.stderr||'')+(r.stdout||'')).match(/version "(\d+)(?:\.(\d+))?/);if(!m)return null;return m[1]==='1'?+m[2]:+m[1]}catch(e){return null}}
function mojangPlatform(){
 if(process.platform==='win32')return process.arch==='ia32'?'windows-x86':process.arch==='arm64'?'windows-arm64':'windows-x64';
 if(process.platform==='darwin')return process.arch==='arm64'?'mac-os-arm64':'mac-os';return 'linux'}
async function installMojangJre(dir){
 log('Descargando Java 8 oficial de Mojang…');status('Descargando Java 8…');
 const all=await getJson(RUNTIME_ALL);
 const ent=(all[mojangPlatform()]||{})['jre-legacy'];if(!ent||!ent[0])throw new Error('Mojang no ofrece Java 8 para esta plataforma');
 const man=await getJson(ent[0].manifest.url);
 const files=Object.entries(man.files);
 for(const [p,v] of files)if(v.type==='directory')fs.mkdirSync(path.join(dir,p),{recursive:true});
 const list=files.filter(([,v])=>v.type==='file');let done=0,next=10;
 await pool(list,8,async([p,v])=>{
  const dest=path.join(dir,p);const raw=v.downloads.raw;
  for(let t=1;t<=3;t++){
   try{const r=await fetch(raw.url);if(!r.ok)throw new Error('HTTP '+r.status);const b=Buffer.from(await r.arrayBuffer());
    if(raw.sha1&&crypto.createHash('sha1').update(b).digest('hex')!==raw.sha1)throw new Error('checksum incorrecto');
    fs.mkdirSync(path.dirname(dest),{recursive:true});fs.writeFileSync(dest,b);if(!IS_WIN&&v.executable)fs.chmodSync(dest,0o755);break}
   catch(e){if(t===3)throw new Error(`${p}: ${e.message}`);await sleep(800*t)}}
  done++;const pc=Math.floor(done/list.length*100);if(pc>=next){log(`Java 8: ${pc}%`);status(`Descargando Java 8 ${pc}%`);next=pc+10}})}
async function installAdoptium(kind,dir){
 if(!IS_WIN)throw new Error('La descarga automatica solo esta disponible en Windows. Instala Java 8 y ponelo en Ajustes.');
 const url=`https://api.adoptium.net/v3/binary/latest/8/ga/windows/x64/${kind}/hotspot/normal/eclipse`;
 const zip=path.join(root,'runtime',`adoptium-${kind}.zip`);
 log(`Descargando ${kind.toUpperCase()} 8 (Adoptium)…`);await download(url,zip,`Descargando ${kind.toUpperCase()} 8`);
 fs.mkdirSync(dir,{recursive:true});await extractZip(zip,{dir});try{fs.unlinkSync(zip)}catch(e){}}
async function ensureJre8(){
 const dir=path.join(root,'runtime','jre8');
 let j=findFile(dir,javaExe);if(j&&javaMajor(j)===8)return j;
 fs.rmSync(dir,{recursive:true,force:true});fs.mkdirSync(dir,{recursive:true});
 try{await installMojangJre(dir)}catch(e){log('No pude usar el Java de Mojang: '+e.message+'. Pruebo con Adoptium…','WARN');fs.rmSync(dir,{recursive:true,force:true});await installAdoptium('jre',dir)}
 j=findFile(dir,javaExe);if(!j||javaMajor(j)!==8)throw new Error('Java 8 se descargo pero no se pudo ejecutar.');
 log('Java 8 listo.');return j}
async function pickJava(){
 if(cfg.javaPath){const m=javaMajor(cfg.javaPath);if(m===8)return cfg.javaPath;log(`La ruta de Java en Ajustes no es Java 8 (detectado: ${m||'ninguno'}). Uso el Java 8 de Noctur.`,'WARN')}
 if(javaMajor('java')===8)return 'java';
 return ensureJre8()}

/* ---------- Forge (se usa el universal jar, NO el instalador) ---------- */
async function ensureForge(ver){
 const v=FORGE[ver];const dir=path.join(root,'forge');const out=path.join(dir,`forge-${v}-universal.jar`);
 try{const z=new AdmZip(out);if(z.getEntry('version.json'))return out}catch(e){}
 const inst=path.join(dir,`forge-${v}-installer.jar`);
 let z=null;
 try{z=new AdmZip(inst)}catch(e){}
 if(!z||!z.getEntry('install_profile.json')){
  log(`Descargando Forge ${v}…`);status('Descargando Forge…');
  await download(`https://maven.minecraftforge.net/net/minecraftforge/forge/${v}/forge-${v}-installer.jar`,inst,'Descargando Forge');
  z=new AdmZip(inst)}
 const uni=z.getEntries().find(e=>/universal\.jar$/.test(e.entryName));
 if(!uni)throw new Error('El instalador de Forge no trae el universal jar. Borra la carpeta .noctur/forge y proba de nuevo.');
 const profile=JSON.parse(z.readAsText('install_profile.json'));
 const uz=new AdmZip(uni.getData());
 if(!uz.getEntry('version.json')){
  if(!profile.versionInfo)throw new Error('El instalador de Forge no trae versionInfo.');
  uz.addFile('version.json',Buffer.from(JSON.stringify(profile.versionInfo)))}
 uz.writeZip(out);
 try{fs.rmSync(path.join(root,'forge',ver),{recursive:true,force:true})}catch(e){}
 log('Forge listo.');return out}

/* ---------- OptiFine (solo o junto a Forge) ---------- */
const OF={'1.8.9':{type:'HD_U',patch:'M5'},'1.7.10':{type:'HD_U',patch:'E7'}};
const ofTag=v=>`${OF[v].type}_${OF[v].patch}`;
const ofFile=v=>`OptiFine_${v}_${ofTag(v)}.jar`;
const ofDir=()=>path.join(root,'optifine');
function loadersFor(ver){
 // Solo se elige uno. En 1.8.9 OptiFine corre dentro de Forge (asi se carga tambien el HUD de Noctur). 1.7.10 es solo OptiFine.
 const l=(cfg.loaders&&cfg.loaders[ver])||[];
 if(ver==='1.7.10')return ['of'];
 return l.includes('of')?['of']:['forge']}
function loadersAll(){return {'1.8.9':loadersFor('1.8.9'),'1.7.10':loadersFor('1.7.10')}}
function validOf(f){try{const z=new AdmZip(f);return !!(z.getEntry('optifine/Patcher.class')||z.getEntry('optifine/Installer.class')||z.getEntry('optifine/OptiFineTweaker.class'))}catch(e){return false}}
async function ensureOfJar(ver){
 const dest=path.join(ofDir(),ofFile(ver));
 if(fs.existsSync(dest)&&validOf(dest))return dest;
 // un jar que el usuario haya copiado a mano a la carpeta optifine
 try{const f=fs.readdirSync(ofDir()).find(x=>/optifine/i.test(x)&&x.includes(ver)&&x.endsWith('.jar')&&validOf(path.join(ofDir(),x)));if(f){log('Uso OptiFine de '+path.join(ofDir(),f));return path.join(ofDir(),f)}}catch(e){}
 const o=OF[ver];
 const urls=[`https://bmclapi2.bangbang93.com/optifine/${ver}/${o.type}/${o.patch}`,`https://optifine.net/download?f=${ofFile(ver)}`];
 let last='';
 for(const u of urls){
  try{log(`Descargando OptiFine ${ver} ${ofTag(ver)}…`);status('Descargando OptiFine…');
   await download(u,dest,'Descargando OptiFine',2);
   if(validOf(dest))return dest;
   last='el archivo bajado no es el jar de OptiFine';try{fs.unlinkSync(dest)}catch(e){}}
  catch(e){last=e.message}}
 fs.mkdirSync(ofDir(),{recursive:true});
 throw new Error(`No pude descargar OptiFine (${last}). Bajalo de optifine.net (OptiFine ${ver} ${o.type.replace('_',' ')} ${o.patch}) y copia el .jar a esta carpeta: ${ofDir()}`)}
async function ensureVanilla(ver){
 const mc=path.join(root,'minecraft');const vdir=path.join(mc,'versions',ver);
 const jar=path.join(vdir,ver+'.jar'),js=path.join(vdir,ver+'.json');
 const okJar=f=>{try{return !!new AdmZip(f).getEntry('net/minecraft/client/main/Main.class')}catch(e){return false}};
 if(fs.existsSync(jar)&&fs.existsSync(js)&&okJar(jar))return {jar,json:JSON.parse(fs.readFileSync(js,'utf8'))};
 try{fs.unlinkSync(jar)}catch(e){}
 status('Descargando Minecraft '+ver+'…');
 const man=await getJson('https://launchermeta.mojang.com/mc/game/version_manifest.json');
 const e=man.versions.find(x=>x.id===ver);if(!e)throw new Error('No encontre Minecraft '+ver+' en el manifiesto de Mojang.');
 const j=await getJson(e.url);
 await download(j.downloads.client.url,jar,'Descargando Minecraft '+ver);
 if(!okJar(jar))throw new Error('El jar de Minecraft '+ver+' se bajo incompleto. Proba de nuevo.');
 fs.writeFileSync(js,JSON.stringify(j));return {jar,json:j}}
async function ensureOptiFine(ver,java){
 const ofj=await ensureOfJar(ver);
 const van=await ensureVanilla(ver);
 const mc=path.join(root,'minecraft');const tag=ofTag(ver);
 const id=`${ver}-OptiFine_${tag}`,vdir=path.join(mc,'versions',id);fs.mkdirSync(vdir,{recursive:true});
 const libOf=path.join(mc,'libraries','optifine','OptiFine',`${ver}_${tag}`,`OptiFine-${ver}_${tag}.jar`);
 fs.mkdirSync(path.dirname(libOf),{recursive:true});fs.copyFileSync(ofj,libOf);
 const libs=[{name:`optifine:OptiFine:${ver}_${tag}`}];
 const z=new AdmZip(ofj);const lw=z.getEntries().find(e=>/^launchwrapper-of-[\d.]+\.jar$/.test(path.basename(e.entryName)));
 if(lw){const lv=path.basename(lw.entryName).match(/launchwrapper-of-([\d.]+)\.jar/)[1];
  const lp=path.join(mc,'libraries','optifine','launchwrapper-of',lv,`launchwrapper-of-${lv}.jar`);fs.mkdirSync(path.dirname(lp),{recursive:true});fs.writeFileSync(lp,lw.getData());
  libs.push({name:`optifine:launchwrapper-of:${lv}`})}
 else libs.push({name:'net.minecraft:launchwrapper:1.12',url:'https://libraries.minecraft.net/'});
 libs.push({name:'org.ow2.asm:asm-all:5.0.3',url:'https://repo1.maven.org/maven2/'});
 // El tweaker de OptiFine (launchwrapper) parchea las clases al cargarlas: el jar de la version es el original de Minecraft.
 fs.copyFileSync(van.jar,path.join(vdir,id+'.jar'));
 fs.writeFileSync(path.join(vdir,ver+'.json'),JSON.stringify(van.json));
 const args=(van.json.minecraftArguments||'--username ${auth_player_name} --version ${version_name} --gameDir ${game_directory} --assetsDir ${assets_root} --assetIndex ${assets_index_name} --uuid ${auth_uuid} --accessToken ${auth_access_token} --userProperties ${user_properties} --userType ${user_type}');
 fs.writeFileSync(path.join(vdir,id+'.json'),JSON.stringify({id,inheritsFrom:ver,type:'release',mainClass:'net.minecraft.launchwrapper.Launch',minecraftArguments:args+' --tweakClass optifine.OptiFineTweaker',libraries:libs}));
 log('OptiFine listo: '+id);return id}
function syncOfMod(game,ver,want){
 const md=path.join(game,'mods');const p=path.join(md,ofFile(ver));
 if(want){fs.mkdirSync(md,{recursive:true});fs.copyFileSync(OFPATH[ver],p)}
 else{try{fs.unlinkSync(p)}catch(e){}}}
const OFPATH={};

/* ---------- Mod de Noctur: se compila en esta PC la primera vez ---------- */
async function ensureJdk8(){
 const dir=path.join(root,'runtime','jdk8');
 let j=findFile(dir,'bin/javac'+(IS_WIN?'.exe':''));if(j)return path.dirname(path.dirname(j));
 fs.rmSync(dir,{recursive:true,force:true});await installAdoptium('jdk',dir);
 j=findFile(dir,'bin/javac'+(IS_WIN?'.exe':''));if(!j)throw new Error('No se pudo instalar el JDK 8.');return path.dirname(path.dirname(j))}
async function ensureGradle(){
 const dir=path.join(root,'runtime','gradle');const bat=IS_WIN?'bin/gradle.bat':'bin/gradle';
 let g=findFile(dir,bat);if(g)return g;
 fs.rmSync(dir,{recursive:true,force:true});fs.mkdirSync(dir,{recursive:true});
 const zip=path.join(root,'runtime','gradle-2.14.1-bin.zip');
 log('Descargando Gradle 2.14.1…');
 try{await download('https://services.gradle.org/distributions/gradle-2.14.1-bin.zip',zip,'Descargando Gradle')}
 catch(e){await download('https://downloads.gradle.org/distributions/gradle-2.14.1-bin.zip',zip,'Descargando Gradle')}
 await extractZip(zip,{dir});try{fs.unlinkSync(zip)}catch(e){}
 g=findFile(dir,bat);if(!g)throw new Error('No se pudo instalar Gradle.');return g}
function sh(cmd,opts){return new Promise((res,rej)=>{
 const p=spawn(cmd,{shell:true,windowsHide:true,...opts});
 const onl=d=>String(d).split(/\r?\n/).filter(Boolean).forEach(l=>log(l,'BUILD'));
 p.stdout.on('data',onl);p.stderr.on('data',onl);p.on('error',rej);
 p.on('close',c=>c===0?res():rej(new Error('Gradle termino con codigo '+c)))})}
async function buildMod(){
 if(building)throw new Error('Ya se esta compilando el mod.');
 building=true;cfg.modTriedVer=MODVER;save();
 try{
  log('=== Compilando el mod de Noctur (solo cuando cambia la version, puede tardar un rato) ===');
  status('Compilando el mod de Noctur… (mira la consola)');
  const jdk=await ensureJdk8();const gradle=await ensureGradle();
  const src=path.join(root,'modbuild');fs.rmSync(src,{recursive:true,force:true});
  copyDir(path.join(__dirname,'modsrc'),src);
  const env={...process.env,JAVA_HOME:jdk,GRADLE_USER_HOME:path.join(root,'gradle-home'),GRADLE_OPTS:'-Xmx2g -Dfile.encoding=UTF-8',
   PATH:path.join(jdk,'bin')+path.delimiter+(process.env.PATH||process.env.Path||'')};
  await sh(`"${gradle}" setupCIWorkspace build --no-daemon`,{cwd:src,env});
  const libs=path.join(src,'build','libs');
  const jar=fs.readdirSync(libs).find(f=>/\.jar$/.test(f)&&!/sources|dev|javadoc/i.test(f));
  if(!jar)throw new Error('La compilacion termino pero no genero el .jar.');
  const md=path.join(instDir('1.8.9'),'mods');fs.mkdirSync(md,{recursive:true});
  for(const f of fs.readdirSync(md))if(/^NocturClient.*\.jar$/i.test(f))fs.unlinkSync(path.join(md,f));
  fs.copyFileSync(path.join(libs,jar),path.join(md,jar));
  cfg.modBuilt=MODVER;save();
  log('=== Mod de Noctur instalado: '+jar+' ===');
 }finally{building=false}}

/* ---------- cuentas ---------- */
async function post(url,body,form){
 const r=await fetch(url,{method:'POST',headers:{'Content-Type':form?'application/x-www-form-urlencoded':'application/json',Accept:'application/json'},body:form?new URLSearchParams(body):JSON.stringify(body)});
 const j=await r.json().catch(()=>({}));
 if(!r.ok&&!form)throw new Error(url.split('/')[2]+' respondio '+r.status+' '+JSON.stringify(j));
 return j}
async function mcLogin(access){
 log('Autenticando con Xbox Live…');
 const x=await post('https://user.auth.xboxlive.com/user/authenticate',{Properties:{AuthMethod:'RPS',SiteName:'user.auth.xboxlive.com',RpsTicket:'d='+access},RelyingParty:'http://auth.xboxlive.com',TokenType:'JWT'});
 log('Obteniendo token XSTS…');
 const s=await post('https://xsts.auth.xboxlive.com/xsts/authorize',{Properties:{SandboxId:'RETAIL',UserTokens:[x.Token]},RelyingParty:'rp://api.minecraftservices.com/',TokenType:'JWT'});
 log('Iniciando sesion en Minecraft…');
 const m=await post('https://api.minecraftservices.com/authentication/login_with_xbox',{identityToken:`XBL3.0 x=${s.DisplayClaims.xui[0].uhs};${s.Token}`});
 const pr=await fetch('https://api.minecraftservices.com/minecraft/profile',{headers:{Authorization:'Bearer '+m.access_token}});
 if(!pr.ok)throw new Error('Esta cuenta Microsoft no tiene Minecraft Java Edition (HTTP '+pr.status+').');
 const p=await pr.json();log('Sesion Microsoft correcta: '+p.name);
 return {type:'ms',name:p.name,uuid:p.id,mc:m.access_token,exp:Date.now()+(m.expires_in-60)*1000}}
async function ensureAcc(){
 const a=cfg.account;if(!a)throw new Error('Inicia sesion primero.');
 if(a.type==='ms'&&Date.now()>a.exp){
  log('Renovando sesion Microsoft…');
  const t=a.live?await post('https://login.live.com/oauth20_token.srf',{grant_type:'refresh_token',client_id:LIVE_CID,refresh_token:a.refresh,redirect_uri:LIVE_REDIR,scope:LIVE_SCOPE},true)
   :await post(BASE+'token',{grant_type:'refresh_token',client_id:cfg.clientId,refresh_token:a.refresh,scope:SCOPE},true);
  if(!t.access_token)throw new Error('La sesion caduco. Volve a iniciar sesion.');
  const n=await mcLogin(t.access_token);n.refresh=t.refresh_token||a.refresh;n.live=!!a.live;cfg.account=n;save()}
 return cfg.account}
function offUuid(n){const h=crypto.createHash('md5').update('OfflinePlayer:'+n).digest();h[6]=(h[6]&15)|48;h[8]=(h[8]&63)|128;return h.toString('hex')}

/* ---------- Boost FPS ---------- */
const BOOST_JVM=['-XX:+UnlockExperimentalVMOptions','-XX:+UseG1GC','-XX:+ParallelRefProcEnabled','-XX:G1NewSizePercent=20','-XX:G1ReservePercent=20','-XX:MaxGCPauseMillis=50','-XX:G1HeapRegionSize=16M','-XX:G1HeapWastePercent=5','-XX:G1MixedGCCountTarget=4','-XX:+DisableExplicitGC','-XX:+PerfDisableSharedMem','-XX:+UseStringDeduplication','-XX:MaxTenuringThreshold=1'];
function boostOpts(ver){const o={renderDistance:'6',fancyGraphics:'false',ao:ver==='1.8.9'?'0':'false',particles:'2',enableVsync:'false',maxFps:'260',entityShadows:'false',mipmapLevels:'0',renderClouds:'false'};if(ver==='1.8.9')o.useVbo='true';return o}
/* OptiFine (optionsof.txt): Fast Render + Fast Math + animaciones inteligentes, como hace Lunar */
function boostOF(){return {ofFastRender:'true',ofFastMath:'true',ofSmartAnimations:'true',ofDynamicLights:'3',ofClouds:'1',ofTrees:'1',ofRain:'1',ofChunkUpdates:'1',ofLagometer:'false'}}
function applyFile(game,fname,want,bkKey,on,label){
 const f=path.join(game,fname),bk=path.join(root,'boost_backup.json');
 let all={};try{all=JSON.parse(fs.readFileSync(bk,'utf8'))}catch(e){}
 let lines=[];try{lines=fs.readFileSync(f,'utf8').split(/\r?\n/)}catch(e){}
 const idx=k=>lines.findIndex(l=>l.startsWith(k+':'));
 if(on){
  if(!all[bkKey]){all[bkKey]={};for(const k in want){const i=idx(k);all[bkKey][k]=i>=0?lines[i].slice(k.length+1):null}fs.mkdirSync(root,{recursive:true});fs.writeFileSync(bk,JSON.stringify(all))}
  for(const k in want){const i=idx(k);if(i>=0)lines[i]=k+':'+want[k];else lines.push(k+':'+want[k])}
  log('Boost FPS: '+label+' optimizadas.')
 }else if(all[bkKey]){
  for(const k in all[bkKey]){const i=idx(k),v=all[bkKey][k];if(v===null){if(i>=0)lines.splice(i,1)}else if(i>=0)lines[i]=k+':'+v;else lines.push(k+':'+v)}
  delete all[bkKey];fs.writeFileSync(bk,JSON.stringify(all));log('Boost FPS apagado: se restauraron tus '+label+'.')
 }else return;
 try{fs.mkdirSync(game,{recursive:true});fs.writeFileSync(f,lines.filter(l=>l!=='').join('\n')+'\n')}catch(e){log('No se pudieron guardar '+fname+': '+e.message,'WARN')}}
function applyBoost(game,ver,on){
 applyFile(game,'options.txt',boostOpts(ver),game,on,'opciones de video');
 // optionsof.txt solo existe/aplica si se usa OptiFine; si no hay archivo se crea igual y OptiFine lo lee al abrir
 if(ver==='1.8.9')applyFile(game,'optionsof.txt',boostOF(),game+'|of',on,'opciones de OptiFine')}

/* ---------- IPC ---------- */
ipcMain.handle('cfg:get',()=>pub());
ipcMain.handle('cfg:set',(_e,c)=>{
 if(c.cos&&typeof c.cos==='object'){const o={};for(const k of ['cosCape','cosWings','cosDragon','cosDemon','cosHalo','cosSnow'])o[k]=!!c.cos[k];cfg.cos=o;cfg.cosDirty=true}
 if(c.ram!=null)cfg.ram=Math.max(1,Math.min(64,+c.ram||4));
 if(c.javaPath!=null)cfg.javaPath=String(c.javaPath).trim();
 if(c.clientId!=null)cfg.clientId=String(c.clientId).trim();
 if(c.relay!=null)cfg.relay=String(c.relay).trim().slice(0,200);
 if(c.autoConsole!=null)cfg.autoConsole=!!c.autoConsole;
 if(c.forgeMode!=null)cfg.forgeMode=!!c.forgeMode;
 if(c.boost!=null)cfg.boost=!!c.boost;
 if(c.loaders&&OF[c.loaders.ver]){cfg.loaders=cfg.loaders||{};cfg.loaders[c.loaders.ver]=(c.loaders.list||[]).filter(x=>x==='of'||(x==='forge'&&c.loaders.ver==='1.8.9')).slice(0,1)}
 save();return pub()});
/* skin: la de Mojang si es premium, la elegida por el usuario, o la de Noctur */
const dataUrl=b=>'data:image/png;base64,'+Buffer.from(b).toString('base64');
const skinFile=()=>path.join(root,'skin.png');
async function mojangSkin(uuid){
 const r=await fetch('https://sessionserver.mojang.com/session/minecraft/profile/'+uuid.replace(/-/g,''));
 if(!r.ok)throw new Error('HTTP '+r.status);
 const j=await r.json();const p=(j.properties||[]).find(x=>x.name==='textures');
 const t=JSON.parse(Buffer.from(p.value,'base64').toString());const u=t.textures&&t.textures.SKIN&&t.textures.SKIN.url;
 if(!u)throw new Error('sin skin');
 const img=await fetch(u);return Buffer.from(await img.arrayBuffer())}
ipcMain.handle('skin:get',async()=>{
 const a=cfg.account;
 if(a&&a.type==='ms'){try{return dataUrl(await mojangSkin(a.uuid))}catch(e){log('No se pudo bajar la skin: '+e.message,'WARN')}}
 try{return dataUrl(fs.readFileSync(skinFile()))}catch(e){}
 return dataUrl(fs.readFileSync(path.join(__dirname,'skin_default.png')))});
ipcMain.handle('cosmetic:get',(_e,id)=>{
 if(!/^[a-z]+$/.test(String(id))||!fs.existsSync(path.join(__dirname,'cosmetics',id+'.png')))return null;
 return dataUrl(fs.readFileSync(path.join(__dirname,'cosmetics',id+'.png')))});
ipcMain.handle('skin:pick',async()=>{
 const a=cfg.account;
 if(a&&a.type==='ms')return mojangSkin(a.uuid).then(dataUrl,()=>null);
 const r=await dialog.showOpenDialog(win,{title:'Elegi tu skin (PNG 64x64)',filters:[{name:'Skin',extensions:['png']}],properties:['openFile']});
 if(r.canceled||!r.filePaths[0])return null;
 const b=fs.readFileSync(r.filePaths[0]);
 if(b.length<24||b.readUInt32BE(0)!==0x89504e47)throw new Error('El archivo no es un PNG.');
 const w=b.readUInt32BE(16),h=b.readUInt32BE(20);
 if(w!==64||(h!==64&&h!==32))throw new Error('La skin tiene que ser de 64x64 (o 64x32).');
 fs.mkdirSync(root,{recursive:true});fs.writeFileSync(skinFile(),b);log('Skin actualizada.');return dataUrl(b)});
ipcMain.handle('acc:offline',(_e,n)=>{
 if(!/^\w{3,16}$/.test(n))throw new Error('Nombre invalido.');
 cfg.account={type:'offline',name:n,uuid:offUuid(n)};save();log('Cuenta no premium: '+n);return pub()});
ipcMain.handle('acc:logout',()=>{cfg.account=null;save();log('Sesion cerrada');return pub()});
function liveWindow(){return new Promise((resolve,reject)=>{
 const url='https://login.live.com/oauth20_authorize.srf?'+new URLSearchParams({client_id:LIVE_CID,response_type:'code',redirect_uri:LIVE_REDIR,scope:LIVE_SCOPE,prompt:'select_account'});
 const w=new BrowserWindow({width:480,height:660,parent:win||undefined,modal:!!win,title:'Iniciar sesión',autoHideMenuBar:true,backgroundColor:'#ffffff',
  webPreferences:{partition:'msauth-'+Date.now(),nodeIntegration:false,contextIsolation:true,sandbox:true}});
 w.setMenu(null);let done=false;
 const fin=(err,code)=>{if(done)return;done=true;try{w.destroy()}catch(e){}err?reject(err):resolve(code)};
 const look=(e,u)=>{if(u&&u.startsWith(LIVE_REDIR)){if(e&&e.preventDefault)e.preventDefault();const q=new URL(u).searchParams;
  if(q.get('code'))fin(null,q.get('code'));else fin(new Error(q.get('error_description')||q.get('error')||'Inicio de sesion cancelado.'))}};
 w.webContents.on('will-redirect',look);w.webContents.on('will-navigate',look);w.webContents.on('did-navigate',(e,u)=>look(null,u));
 w.on('closed',()=>fin(new Error('Inicio de sesion cancelado.')));
 w.loadURL(url).catch(e=>fin(new Error('No se pudo abrir el login de Microsoft: '+e.message)))})}
ipcMain.handle('acc:ms',async()=>{
 if(cfg.clientId){ // modo avanzado: app propia de Azure (codigo de dispositivo)
  const d=await post(BASE+'devicecode',{client_id:cfg.clientId,scope:SCOPE},true);
  if(!d.device_code)throw new Error(d.error_description||'No se pudo iniciar el login de Microsoft.');
  win.webContents.send('ms:code',{code:d.user_code,url:d.verification_uri});
  shell.openExternal(d.verification_uri);
  const end=Date.now()+d.expires_in*1000;let tok;
  while(Date.now()<end){
   await sleep((d.interval||5)*1000);
   const t=await post(BASE+'token',{grant_type:'urn:ietf:params:oauth:grant-type:device_code',client_id:cfg.clientId,device_code:d.device_code},true);
   if(t.access_token){tok=t;break}
   if(t.error&&t.error!=='authorization_pending'&&t.error!=='slow_down')throw new Error(t.error_description||t.error)}
  if(!tok)throw new Error('Se agoto el tiempo para iniciar sesion.');
  const acc=await mcLogin(tok.access_token);acc.refresh=tok.refresh_token;cfg.account=acc;save();return pub()}
 log('Abriendo la ventana de inicio de sesion de Microsoft…');
 const code=await liveWindow();
 const t=await post('https://login.live.com/oauth20_token.srf',{client_id:LIVE_CID,code,grant_type:'authorization_code',redirect_uri:LIVE_REDIR,scope:LIVE_SCOPE},true);
 if(!t.access_token)throw new Error(t.error_description||'Microsoft no devolvio un token.');
 const acc=await mcLogin(t.access_token);acc.refresh=t.refresh_token;acc.live=true;cfg.account=acc;save();return pub()});
ipcMain.handle('console:open',()=>openConsole());
ipcMain.handle('console:history',()=>{conReady=true;return history.slice()});
ipcMain.handle('open:of',()=>{fs.mkdirSync(ofDir(),{recursive:true});return shell.openPath(ofDir())});
ipcMain.handle('open:data',()=>shell.openPath(root));
ipcMain.handle('open:mods',()=>{const d=path.join(instDir('1.8.9'),'mods');fs.mkdirSync(d,{recursive:true});return shell.openPath(d)});
ipcMain.handle('mod:build',async()=>{
 openConsole();
 try{await buildMod()}catch(e){log('No se pudo compilar el mod: '+e.message,'ERROR');throw e}
 return pub()});

ipcMain.handle('game:launch',async(_e,ver)=>{
 if(running)throw new Error('Minecraft ya esta abierto o preparandose.');
 if(!OF[ver])throw new Error('Version no soportada: '+ver);
 running=true;
 if(cfg.autoConsole)openConsole();
 try{
  const a=await ensureAcc();
  log(`Noctur Client launcher 0.4 · Electron ${process.versions.electron} · ${process.platform} ${os.arch()}`);
  log(`Cuenta: ${a.name} (${a.type==='ms'?'Microsoft':'No premium'}) · Version: ${ver} · RAM: ${cfg.ram} GB`);
  status('Preparando Java 8…');
  const java=await pickJava();log('Java 8: '+java);
  const authorization=a.type==='ms'
   ?{access_token:a.mc,client_token:a.uuid,uuid:a.uuid,name:a.name,user_properties:'{}',meta:{type:'msa',demo:false}}
   :{access_token:'0',client_token:'0',uuid:a.uuid,name:a.name,user_properties:'{}',meta:{type:'mojang',demo:false}};
  const game=instDir(ver);fs.mkdirSync(path.join(game,'mods'),{recursive:true});
  const opts={authorization,root:path.join(root,'minecraft'),javaPath:java,version:{number:ver,type:'release'},
   memory:{max:cfg.ram+'G',min:(cfg.boost?cfg.ram:Math.min(cfg.ram,1))+'G'},customArgs:['-Djava.net.preferIPv4Stack=true'].concat(cfg.boost?BOOST_JVM:[]),
   overrides:{gameDirectory:game,url:{mavenForge:'https://maven.minecraftforge.net/'}}};
  try{applyBoost(game,ver,!!cfg.boost)}catch(e){log('Boost FPS: '+e.message,'WARN')}
  const ld=loadersFor(ver),useOF=ld.includes('of'),useForge=ver==='1.8.9';
  log('Loader: '+(useOF?(useForge?'OptiFine (dentro de Forge, con el HUD de Noctur)':'OptiFine'):'Forge'));
  if(useForge){
   status('Preparando Forge…');opts.forge=await ensureForge(ver);
   if(useOF){try{OFPATH[ver]=await ensureOfJar(ver);syncOfMod(game,ver,true)}catch(e){log('OptiFine no se pudo agregar: '+e.message,'ERROR')}}
   else syncOfMod(game,ver,false);
   if(cfg.modBuilt!==MODVER&&cfg.modTriedVer!==MODVER){
    try{await buildMod()}catch(e){log('No se pudo compilar el mod: '+e.message+'. El juego se abre igual, sin el mod. Podes reintentar en Ajustes > Compilar mod.','ERROR')}}
   const jars=fs.readdirSync(path.join(game,'mods')).filter(x=>x.endsWith('.jar'));
   if(jars.length)log('Mods cargados: '+jars.join(', '));
   else log('No hay mods en la carpeta de mods: se inicia Forge sin el HUD de Noctur.','WARN')}
  else if(useOF){
   opts.version.custom=await ensureOptiFine(ver,java);
   log('1.7.10: OptiFine solo. El HUD de Noctur todavia no existe para 1.7.10.','WARN')}
  try{setupSplash(game)}catch(e){log('No se pudo personalizar la pantalla de carga: '+e.message,'WARN')}
  try{fs.mkdirSync(path.join(game,'config'),{recursive:true});fs.writeFileSync(path.join(game,'config','noctur_auth.json'),JSON.stringify({clientId:cfg.clientId||'',relay:cfg.relay||''}))}catch(e){log('No se pudo pasar el Client ID al juego: '+e.message,'WARN')}
  try{if(cfg.cos&&cfg.cosDirty){const cf=path.join(game,'config','noctur_client.json');let d={};try{d=JSON.parse(fs.readFileSync(cf,'utf8'))}catch(e){}
   if(!d||typeof d!=='object')d={};d.nb=Object.assign({},d.nb||{},cfg.cos);fs.writeFileSync(cf,JSON.stringify(d));cfg.cosDirty=false;save();log('Cosmeticos del launcher aplicados.','INFO')}}catch(e){log('No se pudieron aplicar los cosmeticos: '+e.message,'WARN')}
  const l=new Client();
  l.on('debug',m=>log(m,'DEBUG'));l.on('data',m=>{log(m,'GAME');if(/SplashProgress\.getHex|SplashProgress\.start/.test(m)&&/Exception/.test(m)){cfg.noSplashColors=true;save();log('La pantalla de carga personalizada fallo: se desactivan sus colores. Volve a tocar INICIAR.','WARN')}});
  l.on('progress',p=>{if(p.task%40===0||p.task===p.total)log(`Descargando ${p.type}: ${p.task}/${p.total}`);if(win&&!win.isDestroyed())win.webContents.send('progress',p)});
  l.on('close',c=>{running=false;log('El juego se cerro (codigo '+c+')');if(c!==0)openConsole();if(win&&!win.isDestroyed())win.webContents.send('closed',c)});
  status('Iniciando Minecraft…');
  const proc=await l.launch(opts);
  if(!proc)throw new Error('No se pudo iniciar el juego. Mira la consola.');
  log('Juego iniciado.');status('Minecraft en ejecucion');return true
 }catch(e){running=false;log(e.message,'ERROR');openConsole();throw e}});

app.whenReady().then(()=>{
 load();fs.mkdirSync(path.dirname(logFile),{recursive:true});try{fs.writeFileSync(logFile,'')}catch(e){}
 win=new BrowserWindow({width:1280,height:780,minWidth:960,minHeight:640,backgroundColor:'#07040d',title:'Noctur Client',icon:path.join(__dirname,'icon.png'),autoHideMenuBar:true,titleBarStyle:'hidden',titleBarOverlay:{color:'#07040d',symbolColor:'#c084fc',height:40},webPreferences:{preload:path.join(__dirname,'preload.js')}});
 win.setMenu(null);win.loadFile('index.html');log('Noctur Client iniciado.')}).catch(e=>{try{dialog.showErrorBox('Noctur Client',String(e&&e.stack||e))}catch(_){}});
app.on('window-all-closed',()=>app.quit());
