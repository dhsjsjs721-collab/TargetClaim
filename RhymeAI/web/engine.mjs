const RV='аеёиоуыэюя', AC='\u0301';
const map=(keys,values)=>Object.fromEntries([...keys].map((k,i)=>[k,values.split(' ')[i]]));
const RUS=map('абвгдезийклмнопрстуфхцчшщыэюяё','a b v g d e z i j k l m n o p r s t u f x ts tʃ ʂ ɕ ɨ e u a o');
RUS['ж']='ʐ';
const DEVOICE={b:'p',v:'f',g:'k',d:'t',z:'s','ʐ':'ʂ'};
const vowels=new Set('a e i o u ɨ ə ɑ æ ʌ ɔ ʊ ɪ ɛ ɜ ai au oi ei ou ər'.split(' '));
const isRu=w=>/^[а-яё]+$/.test(w);
export const bare=w=>w.toLowerCase().replaceAll(AC,'').trim();
export function ruTail(marked){
marked=marked.toLowerCase().trim();
const w=bare(marked);
if(!isRu(w))return null;
let idx;
if(marked.includes(AC)){
if(marked.split(AC).length!==2)return null;
idx=marked.indexOf(AC)-1;
if(idx<0||!RV.includes(w[idx]))return null;
}else if(w.includes('ё'))idx=w.indexOf('ё');
else{const inds=[...w].map((c,i)=>RV.includes(c)?i:-1).filter(i=>i>=0);if(inds.length!==1)return null;idx=inds[0];}
if(w==='бог')return ['o','x'];
const out=[];
for(let i=idx;i<w.length;i++){
const c=w[i],next=w[i+1]||'',prev=w[i-1]||'';
if('ьъ'.includes(c))continue;
let sound=RUS[c];
if(RV.includes(c)){
if(i!==idx&&'еёюя'.includes(c)&&(RV+'ьъ').includes(prev))out.push('j');
if(c==='и'&&i&&'жшц'.includes(prev))sound='ɨ';
if(i>idx){if('ао'.includes(c))sound='ə';if('ея'.includes(c))sound='жшц'.includes(prev)?'ɨ':'i';}
}else{
if(next&&'еёиюяь'.includes(next)&&!'жшцчщй'.includes(c))sound+='ʲ';
if(!w.slice(i+1).replace(/[ьъ]/g,'')||(next&&'пфктсшхцчщ'.includes(next))){
const plain=sound.replace(/ʲ$/,'');sound=(DEVOICE[plain]||plain)+(sound.endsWith('ʲ')?'ʲ':'');
}}
out.push(sound);
}
if(out.length>1&&out.at(-1)===out.at(-2)&&!vowels.has(out.at(-1)))out.pop();
return out;
}
const groups=['o ɔ ɑ ʌ','i ɪ e ɛ ei','u ʊ ou','a ɑ æ ʌ','ɨ ɪ i','s z θ ð','ʂ ʃ ʒ ʐ ɕ','tʃ dʒ','r l','v w f','b p','g k','d t'].map(s=>new Set(s.split(' ')));
function cost(a,b){
if(a===b)return 0;
const pair=(x,y)=>(a===x&&b===y)||(a===y&&b===x);
if(pair('o','ɔ')||pair('e','ɛ'))return .15;
if(pair('e','i'))return .55;
if(pair('o','ɑ'))return .25;
if(['ʌ','ʊ','u'].some(x=>pair('o',x)))return .65;
if(a.replace(/ʲ$/,'')===b.replace(/ʲ$/,''))return .25;
if(groups.some(g=>g.has(a)&&g.has(b)))return .35;
if(pair('ai','a')||pair('ou','o'))return .5;
return 1;
}
function distance(a,b){
let row=Array.from({length:b.length+1},(_,i)=>i);
for(let i=1;i<=a.length;i++){
const nr=[i];
for(let j=1;j<=b.length;j++)nr.push(Math.min(row[j]+1,nr[j-1]+1,row[j-1]+cost(a[i-1],b[j-1])));
row=nr;
}
return row.at(-1);
}
function canonical(t){const d={a:'ai',o:'oi',u:'u',e:'ei'};return t[1]==='j'&&d[t[0]]?[d[t[0]],...t.slice(2)]:t;}
const eq=(a,b)=>a.length===b.length&&a.every((x,i)=>x===b[i]);
export function features(a,b){
a=canonical(a);b=canonical(b);
const m=Math.max(a.length,b.length);let suffix=0;
for(let i=1;i<=Math.min(a.length,b.length);i++){if(cost(a.at(-i),b.at(-i))>.35)break;suffix++;}
return [1-distance(a,b)/m,1-cost(a[0],b[0]),1-cost(a.at(-1),b.at(-1)),Math.min(a.length,b.length)/m,suffix/m,Number(eq(a,b))];
}
export function score(f,model){
let s=model.c;
for(let j=0;j<model.b.length;j++){let z=model.b[j];for(let i=0;i<f.length;i++)z+=f[i]*model.w[i][j];s+=Math.tanh(z)*model.v[j];}
return 1/(1+Math.exp(-Math.max(-40,Math.min(40,s))));
}
const own=(obj,key)=>Object.hasOwn(obj,key)?obj[key]:null;
const compare=(a,b)=>a<b?-1:a>b?1:0;
const syllables=w=>[...w].filter(c=>RV.includes(c)).length;
export function find(word,data,{limit=12,near=false,englishFull=null}={}){
const w=bare(word), russian=isRu(w);
if(!russian&&!/^[a-z]+$/.test(w))throw Error('Введи одно русское или английское слово.');
let target;
if(russian){
const t=ruTail(word);
if(word.includes(AC)&&!t)throw Error('Поставь одно ударение сразу после гласной.');
target=((word.includes(AC)||w.includes('ё'))&&t)?[t]:own(data.ru,w)||(t?[t]:null);
}else target=own(englishFull||data.en,w);
if(!target?.length)throw Error(russian?'Слово не найдено. Укажи ударение, например пото́к.':'Слово не найдено. Включи полный английский словарь.');
const out={};
for(const [lang,source] of [['ru',data.ru],['en',englishFull||data.en]]){
const same=(lang==='ru')===russian,exact=[],approx=[],cache=new Map();
for(const [candidate,tails] of Object.entries(source)){
if(candidate===w)continue;
if(same&&tails.some(t=>target.some(a=>eq(a,t)))){exact.push(candidate);continue;}
if(same&&!near)continue;
let best=0;
for(const t of tails){
const key=t.join(' ');
if(!cache.has(key)){
let value=0;
for(const a of target){
const f=features(a,t);
if(f[0]>=.60&&f[1]>=.65&&f[2]>=.65&&(same||Math.max(f[1],f[2])>=.85))value=Math.max(value,score(f,data.model)*.7+f[0]*.3);
}
cache.set(key,value);
}
best=Math.max(best,cache.get(key));
}
if(best>=.52)approx.push([candidate,best]);
}
const uncommon=x=>Number(lang==='en'&&!own(data.en,x));
exact.sort((a,b)=>uncommon(a)-uncommon(b)||(lang==='ru'&&russian?Math.abs(syllables(a)-syllables(w))-Math.abs(syllables(b)-syllables(w)):0)||a.length-b.length||compare(a,b));
approx.sort((a,b)=>b[1]-a[1]||uncommon(a[0])-uncommon(b[0])||a[0].length-b[0].length||compare(a[0],b[0]));
out[lang]={exact:exact.slice(0,limit),near:approx.slice(0,limit)};
}
return {russian,...out};
}
