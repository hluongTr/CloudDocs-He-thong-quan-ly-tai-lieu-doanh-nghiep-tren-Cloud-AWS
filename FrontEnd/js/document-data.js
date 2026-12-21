/* Calendar-day filters and explicit duplicate inspection with protected bulk trash. */
const documentDataState={token:null,sequence:0,busy:false,duplicateIds:new Set(),result:null,selected:new Set(),deleteBusy:false};
const dataText=(vi,en)=>currentSettings.language==='en'?en:vi;
function documentCalendarDay(value){
  const date=new Date(value);if(!value||Number.isNaN(date.getTime()))return '';
  const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Ho_Chi_Minh',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(date);
  const get=type=>parts.find(p=>p.type===type)?.value;
  return `${get('year')}-${get('month')}-${get('day')}`;
}
function documentDateMatches(doc,from,to,field='created'){
  if(from&&to&&from>to)return false;
  if(!from&&!to)return true;
  const day=documentCalendarDay(field==='updated'?doc.updated:doc.created);
  return !!day&&(!from||day>=from)&&(!to||day<=to);
}
window.documentDataActive=function(){return !!(document.getElementById('documentDateFrom').value||document.getElementById('documentDateTo').value||document.getElementById('documentDuplicatesOnly').checked);};
window.documentDataMatches=function(doc){
  return documentDateMatches(doc,document.getElementById('documentDateFrom').value,document.getElementById('documentDateTo').value,document.getElementById('documentDateField').value)
    &&(!document.getElementById('documentDuplicatesOnly').checked||documentDataState.duplicateIds.has(Number(doc.id)));
};
window.documentDepartmentValue=doc=>doc.dept;
window.documentDataEndpoint=()=>'/documents';
window.configureDocumentData=function(){const token=getToken();if(documentDataState.token!==token){window.resetDocumentData();documentDataState.token=token;}};
window.resetDocumentData=function(){
  documentDataState.sequence++;documentDataState.token=null;documentDataState.busy=false;documentDataState.result=null;documentDataState.duplicateIds.clear();documentDataState.selected.clear();documentDataState.deleteBusy=false;
  for(const id of ['documentDateFrom','documentDateTo'])document.getElementById(id).value='';
  document.getElementById('documentDateField').value='created';
  document.getElementById('documentDuplicatesOnly').checked=false;
  document.getElementById('documentDataSummary').textContent='';
  document.getElementById('duplicateSelectionCount').textContent='Đã chọn 0';document.getElementById('trashDuplicateSelection').disabled=true;
  document.getElementById('duplicateError').textContent='';document.getElementById('duplicateSummary').textContent='';
  document.getElementById('duplicateContent').replaceChildren();document.getElementById('duplicateModal').classList.add('hidden');updateDuplicateSelection();
};
window.documentDataSummary=function(items){
  const from=document.getElementById('documentDateFrom').value,to=document.getElementById('documentDateTo').value;
  const invalid=from&&to&&from>to;
  document.getElementById('documentDateTo').setCustomValidity?.(invalid?dataText('Ngày kết thúc phải từ ngày bắt đầu trở đi','End date must not precede start date'):'');
  const name=dataText('Thư viện tài liệu','Document library');
  const bytes=items.reduce((sum,d)=>sum+(Number(d.sizeBytes)||0),0);
  document.getElementById('documentDataSummary').textContent=invalid?dataText('Khoảng ngày không hợp lệ.','Invalid date range.'):
    name+' · '+items.length+' '+dataText('tài liệu','documents')+' · '+formatSize(bytes);
};
function displayDuplicateResult(result){
  documentDataState.result=result;
  const eligible=new Set((result.groups||[]).flatMap(g=>g.documents.filter(d=>d.canTrash).map(d=>Number(d.id))));
  documentDataState.selected=new Set([...documentDataState.selected].filter(id=>eligible.has(id)));
  documentDataState.duplicateIds=new Set((result.groups||[]).flatMap(g=>g.documents.map(d=>Number(d.id))));
  const summary=(result.groups||[]).length+' '+dataText('nhóm trùng nội dung','duplicate content groups')+' · '+result.unverified+' '+dataText('tệp chưa kiểm tra','files not checked');
  document.getElementById('duplicateSummary').textContent=summary+(result.failed?' · '+result.failed+' '+dataText('tệp chưa đọc được; có thể thử lại','files could not be read; retry is available'):'');
  document.getElementById('scanDuplicates').disabled=documentDataState.busy||!result.unverified;
  document.getElementById('duplicateContent').innerHTML=(result.groups||[]).map((group,index)=>'<section class="duplicate-group"><h3>'+dataText('Nhóm','Group')+' '+(index+1)+' · '+group.documents.length+' '+dataText('tài liệu','documents')+'</h3><ul>'+group.documents.map(d=>'<li><input type="checkbox" data-duplicate-select="'+Number(d.id)+'" aria-label="Chọn '+escapeHtml(d.title||d.fileName)+'" '+(!d.canTrash?'disabled ':'')+(documentDataState.selected.has(Number(d.id))?'checked ':'')+'><span><strong data-no-translate>'+escapeHtml(d.title||d.fileName)+'</strong><small data-no-translate>'+escapeHtml(d.owner)+' · '+escapeHtml(formatSize(d.size))+'</small>'+(d.blockedReason?'<small class="duplicate-blocked">'+escapeHtml(d.blockedReason)+'</small>':'')+'</span><button type="button" class="secondary-btn" data-duplicate-preview="'+Number(d.id)+'">'+dataText('Xem','Preview')+'</button></li>').join('')+'</ul></section>').join('')||'<p class="muted">'+dataText('Chưa phát hiện tệp trùng trong những tài liệu đã kiểm tra.','No duplicates found among checked documents.')+'</p>';
  updateDuplicateSelection();filterDocs();
}
window.syncDocumentData=async function(){
  if(documentDataState.deleteBusy||!document.getElementById('documentDuplicatesOnly').checked)return;
  const token=getToken(),seq=++documentDataState.sequence;
  const result=await api('/document-data/duplicates');requireSession(token);
  if(seq===documentDataState.sequence)displayDuplicateResult(result);
};
async function inspectDuplicates(scan=false){
  if(documentDataState.busy||documentDataState.deleteBusy)return;
  const token=getToken(),seq=++documentDataState.sequence;documentDataState.busy=true;updateDuplicateSelection();
  document.getElementById('scanDuplicates').disabled=true;document.getElementById('duplicateError').textContent='';
  document.getElementById('duplicateModal').classList.remove('hidden');
  document.getElementById('duplicateSummary').textContent=dataText('Đang kiểm tra…','Checking…');
  try{
    const result=await api('/document-data/duplicates'+(scan?'/scan':''),scan?{method:'POST'}:{});requireSession(token);
    if(seq!==documentDataState.sequence)return;
    documentDataState.busy=false;displayDuplicateResult(result);
  }catch(error){if(token===getToken()&&seq===documentDataState.sequence){document.getElementById('duplicateError').textContent=error.message;document.getElementById('duplicateSummary').textContent=dataText('Không hoàn tất kiểm tra.','Check not completed.');}}
  finally{if(token===getToken()&&seq===documentDataState.sequence){documentDataState.busy=false;document.getElementById('scanDuplicates').disabled=documentDataState.result?!documentDataState.result.unverified:false;updateDuplicateSelection();}}
}
for(const id of ['documentDateFrom','documentDateTo','documentDateField'])document.getElementById(id).addEventListener('change',()=>{selectedDocumentIds.clear();filterDocs();});
document.getElementById('clearDocumentDates').addEventListener('click',()=>{document.getElementById('documentDateFrom').value='';document.getElementById('documentDateTo').value='';selectedDocumentIds.clear();filterDocs();});
document.getElementById('documentDuplicatesOnly').addEventListener('change',async()=>{selectedDocumentIds.clear();try{await window.syncDocumentData();filterDocs();}catch(error){document.getElementById('documentDuplicatesOnly').checked=false;filterDocs();showToast(error.message);}});
document.getElementById('openDuplicateCheck').addEventListener('click',()=>inspectDuplicates());
document.getElementById('scanDuplicates').addEventListener('click',()=>inspectDuplicates(true));
document.getElementById('closeDuplicates').addEventListener('click',()=>document.getElementById('duplicateModal').classList.add('hidden'));
document.getElementById('duplicateModal').addEventListener('click',event=>{if(event.target.id==='duplicateModal')event.target.classList.add('hidden');});
document.getElementById('duplicateContent').addEventListener('click',event=>{const button=event.target.closest('[data-duplicate-preview]');if(button)window.previewDocument(Number(button.dataset.duplicatePreview));});

function updateDuplicateSelection(){
  const disabled=documentDataState.deleteBusy||documentDataState.busy;
  document.getElementById('documentDuplicatesOnly').disabled=disabled;
  document.getElementById('duplicateSelectionCount').textContent=dataText('Đã chọn ','Selected ')+documentDataState.selected.size;
  document.getElementById('trashDuplicateSelection').disabled=disabled||!documentDataState.selected.size;
  document.getElementById('selectDuplicateCopies').disabled=disabled||!(documentDataState.result?.groups||[]).some(g=>g.documents.length>1&&g.documents.some(d=>d.canTrash));
  document.getElementById('clearDuplicateSelection').disabled=disabled||!documentDataState.selected.size;
  document.getElementById('scanDuplicates').disabled=disabled||!documentDataState.result?.unverified;
  for(const checkbox of Array.from(document.querySelectorAll?.('[data-duplicate-select]')||[])){
    const entry=(documentDataState.result?.groups||[]).flatMap(g=>g.documents).find(d=>Number(d.id)===Number(checkbox.dataset.duplicateSelect));
    checkbox.disabled=disabled||!entry?.canTrash;checkbox.checked=documentDataState.selected.has(Number(checkbox.dataset.duplicateSelect));
  }
}
function selectDuplicateCopies(){
  if(documentDataState.deleteBusy||documentDataState.busy)return;
  documentDataState.selected.clear();
  for(const group of documentDataState.result?.groups||[]){
    const docs=[...group.documents].sort((a,b)=>Number(a.id)-Number(b.id));
    const keeper=docs.find(d=>!d.canTrash)||docs[0];
    docs.filter(d=>d.canTrash&&Number(d.id)!==Number(keeper.id)).forEach(d=>documentDataState.selected.add(Number(d.id)));
  }
  updateDuplicateSelection();
}
async function trashSelectedDuplicates(){
  if(documentDataState.deleteBusy||documentDataState.busy)return;
  const selected=(documentDataState.result?.groups||[]).flatMap(g=>g.documents.filter(d=>d.canTrash&&documentDataState.selected.has(Number(d.id))).map(d=>({id:Number(d.id),hash:g.hash})));
  if(!selected.length)return;
  if(selected.length>200){document.getElementById('duplicateError').textContent='Mỗi lần chọn tối đa 200 tài liệu.';return;}
  const allGroups=(documentDataState.result?.groups||[]).filter(g=>g.documents.every(d=>documentDataState.selected.has(Number(d.id)))).length;
  const warning=allGroups?' Bạn đã chọn tất cả bản trong '+allGroups+' nhóm.':'';
  if(!window.confirm('Chuyển '+selected.length+' tài liệu đã chọn vào thùng rác?'+warning+' Tài liệu đang gắn với báo cáo công việc sẽ được giữ lại.'))return;
  const token=getToken(),sequence=++documentDataState.sequence;documentDataState.deleteBusy=true;updateDuplicateSelection();document.getElementById('duplicateError').textContent='';
  try{
    const result=await api('/document-data/duplicates/trash',{method:'POST',body:JSON.stringify({items:selected})});requireSession(token);
    if(sequence!==documentDataState.sequence)return;
    for(const id of result.trashedIds||[])documentDataState.selected.delete(Number(id));
    displayDuplicateResult(result.duplicates);
    document.getElementById('duplicateError').textContent=(result.failures||[]).map(f=>'#'+f.id+': '+f.message).join('\n');
    showToast('Đã chuyển '+(result.trashedIds||[]).length+' tài liệu vào thùng rác.'+((result.failures||[]).length?' Một số tài liệu được giữ lại.':''));
    // Refresh authoritative tables and quota; a refresh failure must not hide the completed deletion result.
    try{await loadDocuments();requireSession(token);await window.loadWorkTasks?.();requireSession(token);}catch(error){if(token===getToken())showToast('Đã xử lý xóa. Hãy làm mới danh sách: '+error.message);}
  }catch(error){if(token===getToken()&&sequence===documentDataState.sequence)document.getElementById('duplicateError').textContent=error.message;}
  finally{if(token===getToken()){documentDataState.deleteBusy=false;updateDuplicateSelection();}}
}
document.getElementById('selectDuplicateCopies').addEventListener('click',selectDuplicateCopies);
document.getElementById('clearDuplicateSelection').addEventListener('click',()=>{if(documentDataState.deleteBusy)return;documentDataState.selected.clear();updateDuplicateSelection();});
document.getElementById('trashDuplicateSelection').addEventListener('click',trashSelectedDuplicates);
document.getElementById('duplicateContent').addEventListener('change',event=>{
  const checkbox=event.target.closest('[data-duplicate-select]');if(!checkbox||documentDataState.deleteBusy||documentDataState.busy)return;
  const id=Number(checkbox.dataset.duplicateSelect),entry=(documentDataState.result?.groups||[]).flatMap(g=>g.documents).find(d=>Number(d.id)===id);
  if(!entry?.canTrash)return;checkbox.checked?documentDataState.selected.add(id):documentDataState.selected.delete(id);updateDuplicateSelection();
});
