import {find} from './engine.mjs';
const $=id=>document.getElementById(id);
const input=$('word'),submit=$('submit'),status=$('status'),results=$('results');
let data,full=null,busy=false;
async function load(name){const r=await fetch(new URL(name,import.meta.url));if(!r.ok)throw Error('Не удалось загрузить '+name);return r.json();}
function section(title,tag,words){
const el=document.createElement('section');el.className='result';
const caption=document.createElement('div');caption.className='tag';caption.textContent=tag;el.append(caption);
const h=document.createElement('h2');h.textContent=title;el.append(h);
const wrap=document.createElement('div');wrap.className='words';el.append(wrap);
if(!words.length){const p=document.createElement('p');p.className='muted';p.textContent='Подходящих вариантов не найдено.';wrap.append(p);}
for(const entry of words){
const [w,s]=Array.isArray(entry)?entry:[entry,null];
const button=document.createElement('button');button.className='word';button.type='button';button.textContent=w;button.title='Нажми для поиска рифм к этому слову';
if(s!==null){const small=document.createElement('small');small.textContent=s.toFixed(2);button.append(small);}
button.addEventListener('click',()=>{input.value=w;search();});wrap.append(button);
}
results.append(el);
}
async function search(){
if(!data||busy||!input.value.trim())return;
busy=true;submit.disabled=true;results.replaceChildren();status.textContent='Поиск рифм…';
const word=input.value;
try{
if($('full').checked&&!full)full=await load('english-full.json');
await new Promise(resolve=>requestAnimationFrame(()=>setTimeout(resolve,0)));
const r=find(word,data,{limit:Number($('limit').value),near:$('near').checked,englishFull:$('full').checked?full:null});
const first=r.russian?'ru':'en',second=r.russian?'en':'ru';
const names={ru:'Русские',en:'Английские'};
section(names[first]+' точные рифмы','01 / совпадение звуков',r[first].exact);
section(names[second]+' созвучия','02 / другой язык',r[second].near);
if($('near').checked)section(names[first]+' неточные рифмы','03 / дополнительные варианты',r[first].near);
status.textContent='Результаты для: '+word;
}catch(e){status.textContent=e.message;}
finally{busy=false;submit.disabled=false;}
}
$('search').addEventListener('submit',e=>{e.preventDefault();search();});
document.querySelectorAll('[data-word]').forEach(b=>b.addEventListener('click',()=>{input.value=b.dataset.word;search();}));
$('stress').addEventListener('click',()=>{
const old=input.value, pos=input.selectionStart??old.length, prev=old.slice(0,pos).replaceAll('\u0301','');
if(!/[аеёиоуыэюя]$/i.test(prev)){status.textContent='Установи курсор после нужной гласной.';input.focus();return;}
input.value=prev+'\u0301'+old.slice(pos).replaceAll('\u0301','');input.focus();input.setSelectionRange(prev.length+1,prev.length+1);
});
try{data=await load('lexicon.json');submit.disabled=false;status.textContent='Введи слово или выбери пример.';}catch(e){status.textContent=e.message+' — открой опубликованную версию или собери сайт через export_web.py.';}
