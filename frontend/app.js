const icons=['◫','▤','⇥','☷','▧','⊘','✦','▣'];
const descriptions=['Контролируйте запасы и работу кухни в одном месте.','Управляйте продуктами, остатками и сроками хранения.','Регистрируйте поступления и отслеживайте историю.','Управляйте блюдами и их составом.','Оформляйте заказы и отслеживайте списания.','Следите за недоступными блюдами.','Используйте продукты с истекающим сроком хранения.','Планируйте пополнение запасов.'];
const pages=['Обзор','Склад','Поставки','Меню','Заказы','Стоп-лист','Горячие предложения','Закупки'];
let state, page=0;
const $=id=>document.getElementById(id);
const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const name=(id,list=state.products)=>list.find(p=>p.id===id)?.name??id;
const table=(heads,rows)=>rows.length?'<table><thead><tr>'+heads.map(h=>'<th>'+esc(h)+'</th>').join('')+'</tr></thead><tbody>'+rows.map(r=>'<tr>'+r.map(v=>'<td>'+esc(v)+'</td>').join('')+'</tr>').join('')+'</tbody></table>':'<p class="muted">Нет данных</p>';
const article=(title,body)=>'<article><h2>'+esc(title)+'</h2>'+body+'</article>';
const input=(key,label,type='text',min=0)=>'<label>'+esc(label)+'<input required name="'+key+'" type="'+type+'" '+(type==='number'?'min="'+min+'" step="1"':'')+'></label>';
const options=list=>list.map(p=>'<option value="'+esc(p.id)+'">'+esc(p.name)+'</option>').join('');
const line=(list,hours=false)=>'<div class="line"><select name="id" required>'+options(list)+'</select><input name="qty" type="number" min="1" step="1" required placeholder="Количество" aria-label="Количество">'+(hours?'<input name="hours" type="number" min="1" step="1" required placeholder="Срок, часы" aria-label="Срок хранения в часах">':'')+'<button type="button" class="secondary remove">Убрать</button></div>';
const form=(endpoint,fields,list=null,hours=false)=>'<form data-endpoint="'+endpoint+'">'+fields+(list?'<div class="lines">'+line(list,hours)+'</div><button type="button" class="secondary add">Добавить строку</button>':'')+'<button>Сохранить</button></form>';
const stock=()=>table(['Продукт','Количество','Годен до','Осталось, ч','Статус'],state.stock.map(s=>[name(s.batch.productId),s.batch.quantity,s.batch.expiresAt.replace('T',' ').slice(0,16),Math.max(0,s.remainingHours),({OK:'В норме',EXPIRING:'Истекает',EXPIRED:'Просрочен'})[s.status]]));
const recipe=d=>Object.entries(d.recipe).map(([id,q])=>name(id)+': '+q).join(', ');
function render(){
 $('title').textContent=pages[page]; $('subtitle').textContent=descriptions[page];
 $('nav').innerHTML=pages.map((p,i)=>'<button data-page="'+i+'" class="'+(i===page?'active':'')+'"><span class="nav-icon">'+icons[i]+'</span><span>'+p+'</span></button>').join('');
 let html='';
 switch(page){
 case 0:
 html='<div class="cards">'+[['Продукты',state.products.length],['Партии',state.stock.length],['Истекают',state.stock.filter(s=>s.status==='EXPIRING').length],['Просрочены',state.stock.filter(s=>s.status==='EXPIRED').length],['Стоп-лист',state.stopList.length]].map(([k,v])=>'<div class="card">'+k+'<strong>'+v+'</strong></div>').join('')+'</div>'+article('Партии на складе',stock());break;
 case 1:html=article('Добавить продукт',form('product',input('name','Название и единица измерения')+input('minimum','Минимальный остаток','number')))+article('Доступные остатки',table(['Продукт','Доступно','Минимум'],state.products.map(p=>[p.name,state.balances[p.id],p.minimum])))+article('Партии',stock());break;
 case 2:html=article('Новая поставка',state.products.length?form('delivery',input('number','Номер поставки'),state.products,true):'Сначала добавьте продукты.')+article('История',table(['Номер','Дата','Продукты'],state.deliveries.map(d=>[d.number,d.createdAt.replace('T',' ').slice(0,16),d.items.map(i=>name(i.productId)+': '+i.quantity).join(', ')])));break;
 case 3:html=article('Новое блюдо',state.products.length?form('dish',input('name','Название блюда'),state.products):'Сначала добавьте продукты.')+article('Меню',table(['Блюдо','Состав','Доступность'],state.dishes.map(d=>[d.name,recipe(d),state.stopList.some(s=>s.id===d.id)?'Стоп-лист':'Доступно'])));break;
 case 4:html=article('Новый заказ',state.dishes.length?form('order','',state.dishes):'Сначала добавьте блюда.')+article('История заказов',table(['Дата','Блюда'],state.orders.map(o=>[o.createdAt.replace('T',' ').slice(0,16),Object.entries(o.dishes).map(([id,q])=>name(id,state.dishes)+' × '+q).join(', ')])));break;
 case 5:html=article('Недоступные блюда',table(['Блюдо','Недостающие ингредиенты'],state.stopList.map(d=>[d.name,Object.entries(d.recipe).filter(([id,q])=>state.balances[id]<q).map(([id,q])=>name(id)+': не хватает '+(q-state.balances[id])).join(', ')])));break;
 case 6:html=article('Рекомендуем продавать в первую очередь',table(['Блюдо','Приоритет','Причина'],state.offers.map(o=>[o.dish.name,o.priority.toFixed(2),o.reason])));break;
 case 7:html=article('Необходимые закупки',table(['Продукт','Доступно','Закупить'],state.purchases.map(p=>[p.product.name,p.available,p.recommended])));break;
 }
 $('content').innerHTML=html;
 document.querySelectorAll('td').forEach(td=>{if(['Просрочен','Стоп-лист'].includes(td.textContent))td.className='bad';if(td.textContent==='Истекает')td.className='warn';if(['В норме','Доступно'].includes(td.textContent))td.className='ok';if(['bad','warn','ok'].includes(td.className)){const badge=document.createElement('span');badge.className='status '+td.className;badge.textContent=td.textContent;td.replaceChildren(badge)}});
}
async function refresh(){const r=await fetch('/api/state',{cache:'no-store'});if(!r.ok)throw Error('Не удалось загрузить данные');state=await r.json();render()}
function notice(message,error=false){$('notice').textContent=message;$('notice').className=error?'bad':'ok'}
$('nav').onclick=e=>{const b=e.target.closest('[data-page]');if(b){page=Number(b.dataset.page);notice('');render()}};
$('refresh').onclick=()=>refresh().catch(e=>notice(e.message,true));
$('content').onclick=e=>{const f=e.target.closest('form');if(!f)return;if(e.target.classList.contains('add'))f.querySelector('.lines').insertAdjacentHTML('beforeend',line(f.dataset.endpoint==='order'?state.dishes:state.products,f.dataset.endpoint==='delivery'));if(e.target.classList.contains('remove')&&f.querySelectorAll('.line').length>1)e.target.closest('.line').remove()};
$('content').onsubmit=async e=>{e.preventDefault();const f=e.target;const button=f.querySelector('button:not([type])');button.disabled=true;try{const r=await fetch('/api/'+f.dataset.endpoint,{method:'POST',body:new URLSearchParams(new FormData(f))});const data=await r.json();if(!r.ok)throw Error(data.error||'Ошибка');await refresh();notice('Данные сохранены')}catch(err){notice(err.message,true)}finally{button.disabled=false}};
refresh().catch(e=>notice(e.message,true));
