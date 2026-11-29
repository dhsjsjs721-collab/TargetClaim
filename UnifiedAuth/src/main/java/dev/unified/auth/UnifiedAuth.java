package dev.unified.auth;

import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.sound.Sound;
import java.time.Duration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class UnifiedAuth extends JavaPlugin implements Listener {
private enum Stage { LEGACY_PIN, CREATE_PASSWORD, CREATE_PIN, LOGIN_PASSWORD, LOGIN_PIN }
private static final class Session {
final UUID uuid;
final String name;
final PlayerConfigurationConnection connection;
final String ip;
final CompletableFuture<Boolean> result=new CompletableFuture<>();
final StringBuilder digits=new StringBuilder(12);
final AtomicBoolean working=new AtomicBoolean();
volatile Stage stage;
volatile boolean passwordVerified;
final String telegramToken=UUID.randomUUID().toString().replace("-","")+UUID.randomUUID().toString().replace("-","").substring(0,16);
volatile boolean artReady;
volatile String preparedPassword;
boolean knownNetwork;
boolean trustedPinOnly;
boolean rememberSubmitted;
int failures;
long lastAction;
boolean remember;
Session(UUID uuid,String name,PlayerConfigurationConnection connection,String ip,Stage stage){
this.uuid=uuid;this.name=name;this.connection=connection;this.ip=ip;this.stage=stage;
}
void erase(){
digits.setLength(0);
preparedPassword=null;
passwordVerified=false;
}
}
private static final class Window {
long opened;
int count;
Window(long now){opened=now;}
}
private final Map<UUID,Session> sessions=new ConcurrentHashMap<>();
private final Map<String,Window> ips=new ConcurrentHashMap<>();
private final Map<String,Window> failuresByAccountIp=new ConcurrentHashMap<>();
private final java.util.Set<UUID> passwordAuthenticated=ConcurrentHashMap.newKeySet();
public boolean isPasswordAuthenticated(UUID uuid){return ready && getConfig().getBoolean("authentication.enabled",true) && passwordAuthenticated.contains(uuid);}

private final java.util.Set<UUID> telegramAuthenticated=ConcurrentHashMap.newKeySet();
public boolean isAuthenticated(UUID uuid){return isPasswordAuthenticated(uuid)||(ready&&telegramAuthenticated.contains(uuid));}
private String telegramUrl(Session s){
if(s.stage!=Stage.LOGIN_PASSWORD&&s.stage!=Stage.LOGIN_PIN)return null;
var plugin=Bukkit.getPluginManager().getPlugin("MinecraftUnified");
if(plugin==null||!plugin.isEnabled())return null;
try{Object url=plugin.getClass().getMethod("telegramLoginUrl",UUID.class,String.class).invoke(plugin,s.uuid,s.telegramToken);
return url instanceof String value&&value.matches("https://t\\.me/[A-Za-z0-9_]{5,32}\\?start=login_[0-9a-f]{48}")?value:null;
}catch(ReflectiveOperationException ex){return null;}
}
public boolean isTelegramLoginPending(UUID uuid,String token){
Session s=sessions.get(uuid);if(s==null||token==null)return false;
synchronized(s){return ready&&!s.result.isDone()&&s.connection.isConnected()&&!s.working.get()&&accounts.exists(s.name)&&(s.stage==Stage.LOGIN_PASSWORD||s.stage==Stage.LOGIN_PIN)&&s.telegramToken.equals(token);}
}
public boolean approveTelegramLogin(UUID uuid,String token){
Session s=sessions.get(uuid);if(s==null)return false;
synchronized(s){
if(!isTelegramLoginPending(uuid,token)||sessions.get(uuid)!=s||isLocked(s.name,s.ip))return false;
telegramAuthenticated.add(uuid);verifiedJoins.put(uuid,false);
if(!s.result.complete(true)){telegramAuthenticated.remove(uuid);verifiedJoins.remove(uuid);return false;}
successes++;failuresByAccountIp.remove(lockKey(s.name,s.ip));s.erase();return true;
}
}
private final Map<UUID,Boolean> verifiedJoins=new ConcurrentHashMap<>();
private ThreadPoolExecutor executor;
private AccountStore legacy;
private DualCredentialStore accounts;
private RememberedIpStore trust;
private volatile boolean ready;
private boolean rememberEnabled,antiBot;
private int maxAttempts,maxPending,timeoutSeconds,ipLimit,maxTracked,legacyPinLength,rememberDays;
private long successes,registered,migrations,denied,rateDenied,trustedLogins;
private int cleanupTask=-1;

@Override public void onEnable(){
saveDefaultConfig();
for(String other:List.of("nLogin","OpeNLogin","AuthMe","AuthMeReloaded")){
if(Bukkit.getPluginManager().getPlugin(other)!=null){
getLogger().severe("Another auth plugin is installed: "+other+". Do not run both.");
Bukkit.getPluginManager().disablePlugin(this);
return;
}
}
if(!getConfig().getBoolean("authentication.enabled",true)){
getLogger().severe("Authentication disabled in config; refusing to enable.");
Bukkit.getPluginManager().disablePlugin(this);
return;
}
maxAttempts=clamp(getConfig().getInt("authentication.maximum-attempts-per-connection",3),1,5);
maxPending=clamp(getConfig().getInt("authentication.maximum-pending-connections",50),5,200);
timeoutSeconds=clamp(getConfig().getInt("authentication.timeout-seconds",120),30,300);
legacyPinLength=clamp(getConfig().getInt("authentication.legacy-pin-length",8),6,12);
antiBot=getConfig().getBoolean("antibot.enabled",true);
ipLimit=clamp(getConfig().getInt("antibot.max-new-connections-per-ip-per-minute",24),3,200);
maxTracked=clamp(getConfig().getInt("antibot.maximum-tracked-addresses",4000),100,50000);
int rounds=clamp(getConfig().getInt("authentication.pbkdf2-iterations",260000),150000,700000);
rememberDays=clamp(getConfig().getInt("remember-ip.expire-after-days",7),1,30);
try{
legacy=new AccountStore(getDataFolder().toPath().resolve("accounts.properties"),rounds);
accounts=new DualCredentialStore(getDataFolder().toPath().resolve("credentials-v2.properties"),rounds);
}catch(IOException failure){
getLogger().severe("Account database cannot be loaded. Authentication locked: "+failure.getMessage());
Bukkit.getPluginManager().registerEvents(this,this);
return;
}
executor=new ThreadPoolExecutor(1,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64),task->{
Thread thread=new Thread(task,"UnifiedAuth-password-hash");
thread.setDaemon(true);
return thread;
},new ThreadPoolExecutor.AbortPolicy());
boolean wantsRemember=getConfig().getBoolean("remember-ip.enabled",true);
if(wantsRemember){
try{
trust=new RememberedIpStore(getDataFolder().toPath().resolve("v3-network-history"),rememberDays);
rememberEnabled=true;
}catch(IOException failure){
getLogger().warning("Remember IP unavailable; full authentication still required: "+failure.getMessage());
}
}
ready=true;
Bukkit.getPluginManager().registerEvents(this,this);
cleanupTask=Bukkit.getScheduler().scheduleSyncRepeatingTask(this,()->{
long now=System.currentTimeMillis();
ips.entrySet().removeIf(entry->now-entry.getValue().opened>120000);
failuresByAccountIp.entrySet().removeIf(entry->now-entry.getValue().opened>900000);
},1200,1200);
getLogger().info("Pre-world password then PIN; "+accounts.count()+" v2 accounts, "+legacy.count()+" legacy records. IP remember="+rememberEnabled);
getLogger().warning("Vanilla Minecraft dialog text input SHOWS password characters. Use a private screen.");
}
@Override public void onDisable(){
ready=false;
if(cleanupTask!=-1)Bukkit.getScheduler().cancelTask(cleanupTask);
sessions.values().forEach(s->{s.result.complete(false);s.erase();});
sessions.clear();
ips.clear();
failuresByAccountIp.clear();
passwordAuthenticated.clear();
telegramAuthenticated.clear();
verifiedJoins.clear();
if(executor!=null)executor.shutdownNow();
}
private static int clamp(int value,int min,int max){return Math.max(min,Math.min(max,value));}

@EventHandler(priority=EventPriority.LOWEST)
public void prelogin(AsyncPlayerPreLoginEvent event){
if(!ready){
event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,branded("Сервис авторизации недоступен",DANGER));
return;
}
if(!antiBot)return;
InetAddress remote=event.getAddress();
if(remote==null)return;
String key=remote.getHostAddress();
if(ips.size()>=maxTracked && !ips.containsKey(key)){
rateDenied++;
event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,branded("Слишком много подключений",DANGER));
return;
}
long now=System.currentTimeMillis();
Window window=ips.compute(key,(k,v)->{
if(v==null)return new Window(now);
if(now-v.opened>60000){v.opened=now;v.count=0;}
return v;
});
synchronized(window){
window.count++;
if(window.count>ipLimit){
rateDenied++;
event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,branded("Слишком много подключений. Попробуйте позже.",DANGER));
}
}
}

@EventHandler
public void configure(AsyncPlayerConnectionConfigureEvent event){
PlayerConfigurationConnection connection=event.getConnection();
if(!ready){connection.disconnect(branded("Авторизация недоступна",DANGER));return;}
UUID uuid=connection.getProfile().getId();
String username=connection.getProfile().getName();
if(uuid==null || username==null || !username.matches("[A-Za-z0-9_]{3,16}")){
connection.disconnect(branded("Недопустимое имя игрока",DANGER));return;
}
String name=username.toLowerCase(Locale.ROOT);
if(sessions.containsKey(uuid)){
connection.disconnect(branded("Сессия авторизации уже существует",DANGER));return;
}
InetSocketAddress address=connection.getClientAddress();
String ip=address==null||address.getAddress()==null?null:address.getAddress().getHostAddress();
// A trusted network can skip the password only with explicit server policy.
boolean knownNetwork=accounts.exists(name) && rememberEnabled && ip!=null &&
trust.isTrusted(name,uuid,ip,System.currentTimeMillis());
if(isLocked(name,ip)){
denied++;
connection.disconnect(branded("Слишком много попыток входа. Попробуйте позже.",DANGER));
return;
}
if(sessions.size()>=maxPending){
denied++;
connection.disconnect(branded("Очередь входа заполнена",DANGER));return;
}
boolean pinOnly=knownNetwork && getConfig().getBoolean("remember-ip.pin-only-on-trusted-network",false) && (Bukkit.getOnlineMode() || getConfig().getBoolean("remember-ip.allow-offline-pin-only",false));
Stage initial=accounts.exists(name)?(pinOnly?Stage.LOGIN_PIN:Stage.LOGIN_PASSWORD):legacy.exists(name)?Stage.LEGACY_PIN:Stage.CREATE_PASSWORD;
Session s=new Session(uuid,name,connection,ip,initial);
s.knownNetwork=knownNetwork;
s.trustedPinOnly=pinOnly;
s.remember=knownNetwork;
if(sessions.putIfAbsent(uuid,s)!=null){
connection.disconnect(branded("Сессия авторизации уже активна",DANGER));return;
}
try{
// Paper sends the configured server pack itself. Sending it again during
// configuration can cause an unexpected server_resource_pack task finish.
s.artReady=false;
if(!s.connection.isConnected())return;
s.result.completeOnTimeout(false,timeoutSeconds,TimeUnit.SECONDS);
render(s,null);
if(!s.result.join()){
denied++;
connection.disconnect(branded("Неверные данные или время входа истекло",DANGER));
}
}catch(Exception error){
denied++;
connection.disconnect(branded("Не удалось завершить авторизацию",DANGER));
}finally{
sessions.remove(uuid,s);
s.erase();
}
}

private boolean prepareResourcePack(Session s){
var configured=Bukkit.getServerResourcePack();
if(configured==null||configured.getUrl().isBlank()){getLogger().warning("No server resource pack configured; rendering plain authentication.");return false;}
try{
String hash=configured.getHash();
if(hash==null||!hash.matches("[0-9a-fA-F]{40}"))throw new IllegalArgumentException("Invalid SHA-1");
var info=net.kyori.adventure.resource.ResourcePackInfo.resourcePackInfo().id(configured.getId()).uri(java.net.URI.create(configured.getUrl())).hash(hash).build();
var loaded=new CompletableFuture<Boolean>();
var request=net.kyori.adventure.resource.ResourcePackRequest.resourcePackRequest().packs(info).required(configured.isRequired()).replace(false)
.prompt(Component.text("Land of Losers · Загрузка ресурсов сервера"))
.callback((id,status,audience)->{
if(!id.equals(info.id()))return;
getLogger().info("Resource pack (configuration): "+s.name+" -> "+status);
switch(status.name()){
case "SUCCESSFULLY_LOADED" -> loaded.complete(true);
case "DECLINED","FAILED_DOWNLOAD","FAILED_RELOAD","DISCARDED","INVALID_URL" -> loaded.complete(false);
default -> {}
}
}).build();
s.connection.getAudience().sendResourcePacks(request);
boolean ok=loaded.completeOnTimeout(false,35,TimeUnit.SECONDS).join();
if(!ok)getLogger().warning("Resource pack not confirmed for "+s.name+"; using plain auth screen.");
return ok;
}catch(RuntimeException ex){getLogger().warning("Cannot send resource pack before auth: "+ex.getMessage());return false;}
}
private static final TextColor GOLD=TextColor.color(0xF5C875);
private static final TextColor MINT=TextColor.color(0x68E5B1);
private static final TextColor ICE=TextColor.color(0xA88BFF);
private static final TextColor ROSE=TextColor.color(0xF1C6FF);
private static final TextColor MUTED=TextColor.color(0xA7B7CB);
private static final TextColor DANGER=TextColor.color(0xFF7979);
private static Component accent(String value,TextColor color){
return Component.text(value,color).decorate(TextDecoration.BOLD);
}
private String brandName(){
return getConfig().getString("branding.name","Land of Losers");
}
private Component brand(){
String name=brandName();
Component result=Component.empty();
int[] chars=name.codePoints().toArray();
for(int i=0;i<chars.length;i++){
float t=chars.length<=1?0f:(float)i/(chars.length-1);
int red=Math.round(168+(241-168)*t);
int green=Math.round(139+(198-139)*t);
int blue=255;
result=result.append(accent(new String(Character.toChars(chars[i])),TextColor.color(red,green,blue)));
}
return result;
}
private Component branded(String message,TextColor color){
return brand().append(Component.text(" · ",MUTED)).append(Component.text(message,color));
}
private ActionButton button(String caption,String id){
return button(caption,id,ICE,80,brandName());
}
private ActionButton button(String caption,String id,TextColor color,int width,String hint){
return ActionButton.create(accent(caption,color),Component.text(hint,MUTED),width,
DialogAction.customClick(Key.key("unifiedauth:"+id),null));
}
private static boolean passwordStage(Stage stage){
return stage==Stage.CREATE_PASSWORD || stage==Stage.LOGIN_PASSWORD;
}
private void render(Session s,String notice){
if(s.result.isDone() || !s.connection.isConnected())return;
Stage stage=s.stage;
boolean password=passwordStage(stage);
boolean create=stage==Stage.CREATE_PASSWORD || stage==Stage.CREATE_PIN;
String label=stage==Stage.LEGACY_PIN?"Обновление аккаунта":create?"Регистрация":"Авторизация";
DialogBase.Builder base=DialogBase.builder(brand().append(Component.text(" · "+(create?"Регистрация":stage==Stage.LEGACY_PIN?"Обновление":"Вход")+" "+(password?"1/2":"2/2"),MUTED))).canCloseWithEscape(false);
List<DialogInput> inputs=new ArrayList<>();
List<ActionButton> buttons=new ArrayList<>();
List<DialogBody> body=new ArrayList<>();
if(notice!=null)body.add(DialogBody.plainMessage(Component.text(notice,DANGER)));
if(password){


inputs.add(DialogInput.text("password",accent(create?"Создайте пароль (10–64)":"Пароль",ICE)).width(160).initial("").maxLength(64).build());
if(rememberEnabled && s.ip!=null){
inputs.add(DialogInput.bool("remember",Component.text("Запомнить текущий IP на "+rememberDays+" дн.",GOLD),s.remember,"yes","no"));
}
body.add(DialogBody.plainMessage(Component.text("Пароль виден на экране.",MUTED),160));
buttons.add(button("Далее →","submit-password",MINT,96,"Перейти к PIN-коду"));
}else{
int length=stage==Stage.LEGACY_PIN?legacyPinLength:4;
if(s.trustedPinOnly)body.add(DialogBody.plainMessage(Component.text("Доверенная сеть. Введите PIN.",MINT)));
body.add(DialogBody.plainMessage(accent((stage==Stage.LEGACY_PIN?"Старый PIN: ":create?"Новый PIN: ":"PIN: ")+"● ".repeat(s.digits.length())+"○ ".repeat(Math.max(0,length-s.digits.length())),GOLD)));
for(int i=1;i<=9;i++)buttons.add(button(Integer.toString(i),"digit"+i,ICE,32,"Цифра "+i));
buttons.add(button("⌫","back",ROSE,32,"Удалить цифру"));
buttons.add(button("0","digit0",ICE,32,"Цифра 0"));
buttons.add(button("✓","submit-pin",MINT,32,"Подтвердить PIN"));
if(s.trustedPinOnly)buttons.add(button("Пароль","full-login",ICE,96,"Вход с паролем"));
}
String tg=telegramUrl(s);
if(tg!=null){
body.add(DialogBody.plainMessage(Component.text("Вместо пароля и PIN можно подтвердить вход в привязанном Telegram. Подтверждайте только свой вход.",MINT)));
buttons.add(ActionButton.create(accent("Войти через Telegram",MINT),Component.text("Открыть бота и подтвердить текущий вход",MUTED),160,DialogAction.staticAction(net.kyori.adventure.text.event.ClickEvent.openUrl(tg))));
}
base.body(body);
if(!inputs.isEmpty())base.inputs(inputs);
Dialog dialog=Dialog.create(builder->builder.empty().base(base.build()).type(DialogType.multiAction(buttons).columns(password?1:3).build()));
s.connection.getAudience().showDialog(dialog);
}
private void renderLater(Session s,String notice){
Bukkit.getScheduler().runTask(this,()->{
if(sessions.get(s.uuid)==s && !s.result.isDone())render(s,notice);
});
}
@EventHandler
public void click(PlayerCustomClickEvent event){
String id=event.getIdentifier().asString();
if(!id.startsWith("unifiedauth:"))return;
if(!(event.getCommonConnection() instanceof PlayerConfigurationConnection connection))return;
UUID uuid=connection.getProfile().getId();
if(uuid==null)return;
Session s=sessions.get(uuid);
if(s==null || s.connection!=connection)return;
String action=id.substring("unifiedauth:".length());
synchronized(s){
if(s.result.isDone() || s.working.get())return;
long now=System.currentTimeMillis();
if(now-s.lastAction<60)return;
s.lastAction=now;
Stage stage=s.stage;
if(passwordStage(stage)){
if(!action.equals("submit-password"))return;
DialogResponseView response=event.getDialogResponseView();
String password=response==null?null:response.getText("password");
if(!passwordValid(password)){
renderLater(s,"Пароль должен содержать от 10 до 64 символов.");return;
}
Boolean remember=response.getBoolean("remember");
s.rememberSubmitted=remember!=null && rememberEnabled && s.ip!=null;
if(s.rememberSubmitted)s.remember=remember;
if(stage==Stage.CREATE_PASSWORD){
runCrypto(s,stage,()->{
String prepared=accounts.preparePassword(password);
synchronized(s){
if(s.result.isDone())return false;
s.preparedPassword=prepared;
}
return true;
},false);
}else runCrypto(s,stage,()->accounts.verifyPassword(s.name,password),false);
return;
}
if(action.equals("full-login") && s.trustedPinOnly && stage==Stage.LOGIN_PIN){
s.trustedPinOnly=false;
s.digits.setLength(0);
s.stage=Stage.LOGIN_PASSWORD;
renderLater(s,null);return;
}
int length=stage==Stage.LEGACY_PIN?legacyPinLength:4;
if(action.startsWith("digit")&&action.length()==6){
char digit=action.charAt(5);
if(digit>='0'&&digit<='9'&&s.digits.length()<length)s.digits.append(digit);
renderLater(s,null);return;
}
if(action.equals("back")){
if(!s.digits.isEmpty())s.digits.setLength(s.digits.length()-1);
renderLater(s,null);return;
}
if(!action.equals("submit-pin"))return;
if(s.digits.length()!=length){renderLater(s,"Введите все цифры PIN.");return;}
String pin=s.digits.toString();
s.digits.setLength(0);
if(stage==Stage.LEGACY_PIN){
runCrypto(s,stage,()->legacy.authenticate(s.name,pin),false);return;
}
if(!s.passwordVerified && !(stage==Stage.LOGIN_PIN && s.trustedPinOnly && rememberEnabled && s.ip!=null && trust.isTrusted(s.name,s.uuid,s.ip,System.currentTimeMillis()))){s.result.complete(false);return;}
if(stage==Stage.CREATE_PIN){
String prepared=s.preparedPassword;
if(prepared==null){s.result.complete(false);return;}
boolean migration=legacy.exists(s.name);
runCrypto(s,stage,()->!s.result.isDone() && accounts.registerPrepared(s.name,pin,prepared) && accounts.verifyPin(s.name,pin),migration);
}else if(stage==Stage.LOGIN_PIN){
runCrypto(s,stage,()->accounts.verifyPin(s.name,pin),false);
}
}
}
private boolean passwordValid(String value){return value!=null&&value.length()>=10&&value.length()<=64;}
@FunctionalInterface private interface Check {boolean run() throws Exception;}
private void runCrypto(Session s,Stage submitted,Check check,boolean migrated){
if(!s.working.compareAndSet(false,true))return;
try{
executor.execute(()->{
boolean ok=false;
try{ok=check.run();}
catch(Exception error){getLogger().warning("Credential check/save failed for "+s.name+" ("+error.getClass().getSimpleName()+"). Access denied.");}
boolean passed=ok;
if(passed && !s.result.isDone() && (submitted==Stage.CREATE_PIN || submitted==Stage.LOGIN_PIN) && s.passwordVerified &&
s.rememberSubmitted && rememberEnabled && s.ip!=null){
try{
if(s.remember)trust.trust(s.name,s.uuid,s.ip,System.currentTimeMillis());
else if(trust.isTrusted(s.name,s.uuid,s.ip,System.currentTimeMillis()))trust.forget(s.name,s.uuid);
}catch(IOException error){getLogger().warning("Could not update remembered IP; credentials still verified.");}
}
try{
Bukkit.getScheduler().runTask(this,()->{
synchronized(s){
try{
if(sessions.get(s.uuid)!=s || s.result.isDone() || s.stage!=submitted)return;
if(!passed){
if(submitted==Stage.CREATE_PIN){
// Do not keep showing registration when saving fails: diagnose it and
// fail closed, never accidentally allow an unauthenticated player in.
if(accounts.exists(s.name)){
s.erase();
s.stage=Stage.LOGIN_PASSWORD;
render(s,"Учётная запись уже существует. Теперь войдите.");
}else{
getLogger().severe("Account registration could not be persisted for "+s.name+". Check plugins/UnifiedAuth folder permissions.");
s.result.complete(false);
}
return;
}
failure(s,passwordStage(submitted)?"Неверный пароль.":"Неверный PIN.");return;
}
switch(submitted){
case LEGACY_PIN -> {
s.stage=Stage.CREATE_PASSWORD;
render(s,null);
}
case CREATE_PASSWORD -> {
s.passwordVerified=true;
s.stage=Stage.CREATE_PIN;
render(s,null);
}
case LOGIN_PASSWORD -> {
s.passwordVerified=true;
s.stage=Stage.LOGIN_PIN;
render(s,null);
}
case CREATE_PIN -> {
failuresByAccountIp.remove(lockKey(s.name,s.ip));
registered++;
if(migrated)migrations++;
passwordAuthenticated.add(s.uuid);
verifiedJoins.put(s.uuid,true);
s.erase();
s.result.complete(true);
}
case LOGIN_PIN -> {
failuresByAccountIp.remove(lockKey(s.name,s.ip));
successes++;
if(s.passwordVerified)passwordAuthenticated.add(s.uuid);
else if(s.trustedPinOnly)trustedLogins++;
verifiedJoins.put(s.uuid,false);
s.erase();
s.result.complete(true);
}
default -> {}
}
}finally{s.working.set(false);}
}
});
}catch(IllegalStateException shutdown){s.result.complete(false);}
});
}catch(RejectedExecutionException overloaded){s.working.set(false);s.result.complete(false);}
}
private void failure(Session s,String message){
s.failures++;
recordFailure(s.name,s.ip);
s.digits.setLength(0);
if(isLocked(s.name,s.ip) || s.failures>=maxAttempts){s.result.complete(false);return;}
renderLater(s,message+" Осталось попыток: "+(maxAttempts-s.failures)+".");
}
private String lockKey(String name,String ip){return name+"|"+(ip==null?"unknown":ip);}
private boolean isLocked(String name,String ip){
Window w=failuresByAccountIp.get(lockKey(name,ip));
if(w==null)return false;
long now=System.currentTimeMillis();
if(now-w.opened>900000){failuresByAccountIp.remove(lockKey(name,ip));return false;}
return w.count>=8;
}
private void recordFailure(String name,String ip){
if(failuresByAccountIp.size()>10000)failuresByAccountIp.clear();
long now=System.currentTimeMillis();
failuresByAccountIp.compute(lockKey(name,ip),(key,w)->{
if(w==null||now-w.opened>900000)w=new Window(now);
w.count++;return w;
});
}
@EventHandler public void closed(PlayerConnectionCloseEvent event){
Session s=sessions.remove(event.getPlayerUniqueId());
passwordAuthenticated.remove(event.getPlayerUniqueId());
telegramAuthenticated.remove(event.getPlayerUniqueId());
verifiedJoins.remove(event.getPlayerUniqueId());
if(s!=null){s.result.complete(false);s.erase();}
}

@EventHandler(priority=EventPriority.MONITOR)
public void welcome(PlayerJoinEvent event){
Player player=event.getPlayer();
Boolean first=verifiedJoins.remove(player.getUniqueId());
if(first==null || !getConfig().getBoolean("welcome.enabled",true))return;
Bukkit.getScheduler().runTaskLater(this,()->{
if(!player.isOnline() || Bukkit.getPlayer(player.getUniqueId())!=player)return;
player.showTitle(Title.title(accent(getConfig().getString("welcome.text","Ты лузер. Всё, пока."),ROSE),Component.empty(),
Title.Times.times(Duration.ofMillis(350),Duration.ofSeconds(3),Duration.ofMillis(700))));
},10L);
}

@Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
if(args.length>0 && args[0].equalsIgnoreCase("remember")){
if(!(sender instanceof Player player)){sender.sendMessage("Only players can manage remembered IPs.");return true;}
if(!rememberEnabled || trust==null){player.sendMessage("Remember IP is disabled on this server.");return true;}
String name=player.getName().toLowerCase(Locale.ROOT);
UUID uuid=player.getUniqueId();
if(!accounts.exists(name)){player.sendMessage("Account upgrade has not been completed.");return true;}
InetSocketAddress address=player.getConnection().getClientAddress();
String ip=address==null||address.getAddress()==null?null:address.getAddress().getHostAddress();
if(ip==null){player.sendMessage("Cannot obtain IP; PIN/password required.");return true;}
String action=args.length>1?args[1].toLowerCase(Locale.ROOT):"status";
if(action.equals("status")){
long until=trust.trustedUntil(name,uuid,ip,System.currentTimeMillis());
player.sendMessage(until==0?"Этот IP не запомнен.":"Сеть запомнена ещё на "+Math.max(0,(until-System.currentTimeMillis()+86399999)/86400000)+" дн. "+"Режим входа зависит от политики сервера.");
}else if(action.equals("on") || action.equals("off") || action.equals("forget")){
try{
executor.execute(()->{
try{
if(action.equals("on")){
if(!passwordAuthenticated.contains(uuid)){
Bukkit.getScheduler().runTask(this,()->player.sendMessage("Для нового доверия IP войдите с полным паролем."));
return;
}
trust.trust(name,uuid,ip,System.currentTimeMillis());
}
else trust.forget(name,uuid);
Bukkit.getScheduler().runTask(this,()->player.sendMessage(action.equals("on")?"IP запомнен. Режим входа зависит от политики сервера.":"Запоминание IP отключено."));
}catch(IOException failure){
getLogger().warning("Trust database update failed: "+failure.getMessage());
Bukkit.getScheduler().runTask(this,()->player.sendMessage("Could not save this preference."));
}
});
}catch(RejectedExecutionException busy){player.sendMessage("Auth service is busy.");}
}else player.sendMessage("Usage: /ua remember [on|off|status]");
return true;
}
if(sender.hasPermission("unifiedauth.admin")){
sender.sendMessage("UnifiedAuth 1.6.5: v2Accounts="+(accounts==null?0:accounts.count())+" legacy="+(legacy==null?0:legacy.count())+" pending="+sessions.size()+" successes="+successes+" created="+registered+" migrated="+migrations+" trustedLogins="+trustedLogins+" rateDenied="+rateDenied+" rememberEnabled="+rememberEnabled+" passwordSkip="+getConfig().getBoolean("remember-ip.pin-only-on-trusted-network",false)+" allowOfflinePinOnly="+getConfig().getBoolean("remember-ip.allow-offline-pin-only",false));
}else sender.sendMessage("Usage: /ua remember [on|off|status]");
return true;
}
}
