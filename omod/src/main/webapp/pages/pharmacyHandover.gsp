<%
ui.decorateWith("appui", "standardEmrPage")
ui.includeCss("phsurveillance", "phsurveillance.css")
def locations=binding.hasVariable('pharmacyLocations')?pharmacyLocations:[]
def selected=binding.hasVariable('selectedPharmacyLocation')?selectedPharmacyLocation:null
def balances=binding.hasVariable('inventoryBalances')?inventoryBalances:[]
def displayedBalances=binding.hasVariable('displayedInventoryBalances')?displayedInventoryBalances:[]
def handovers=binding.hasVariable('pharmacyHandovers')?pharmacyHandovers:[]
def ages=binding.hasVariable('pharmacyHandoverAges')?pharmacyHandoverAges:[:]
def senderProgress=binding.hasVariable('pharmacySenderProgress')?pharmacySenderProgress:[:]
def receiverProgress=binding.hasVariable('pharmacyReceiverProgress')?pharmacyReceiverProgress:[:]
def signatureActions=binding.hasVariable('pharmacySignatureActions')?pharmacySignatureActions:[:]
def editBalances=binding.hasVariable('pharmacyEditBalances')?pharmacyEditBalances:[:]
def currentPersonId=outgoingUser?.person?.personId
%>
<script>var breadcrumbs=[{icon:"icon-home",link:'/'+OPENMRS_CONTEXT_PATH+'/index.htm'},{label:"Pharmacy Handover"}];function togglePendingItems(id){var row=document.getElementById(id);row.style.display=row.style.display==='table-row'?'none':'table-row';}

function syncProviderId(input){var options=document.getElementById("pharmacyProviderChoices").options,id="",i;for(i=0;i<options.length;i++){if(options[i].value===input.value){id=options[i].getAttribute("data-provider-id");break;}}input.nextElementSibling.value=id;if(!id)input.setCustomValidity("Select a provider from the suggestions.");else input.setCustomValidity("");}
function addProviderRow(containerId,name,required){var box=document.getElementById(containerId),row=document.createElement('div');row.className='ph-team-row';row.innerHTML='<input type="text" list="pharmacyProviderChoices" class="ph-provider-search" placeholder="Type provider name" onchange="syncProviderId(this)" '+(required?'required':'')+'/><input type="hidden" name="'+name+'"/><button type="button" onclick="removeProviderRow(this)">Remove</button>';box.appendChild(row);row.querySelector('input').focus();}
function removeProviderRow(button){var row=button.parentNode,box=row.parentNode;if(box.id==='newReceivingTeam'&&box.children.length===1){row.querySelector('input[type=text]').value='';row.querySelector('input[type=hidden]').value='';}else box.removeChild(row);}
</script>
<div class="ph-page">
${ui.includeFragment("phsurveillance","handoverNavigation",[activeTab:"pharmacy"])}
<% if(binding.hasVariable('pharmacyHandoverMessage')){%><div class="ph-alert-success">${pharmacyHandoverMessage}</div><%}%>
<% if(binding.hasVariable('pharmacyHandoverError')){%><div class="ph-alert-error">${pharmacyHandoverError}</div><%}%>
<datalist id="pharmacyProviderChoices"><%providers.each{p->if(!p.retired){%><option value="${p.name}" data-provider-id="${p.providerId}"></option><%}}%></datalist>

<form method="get" action="${ui.pageLink('phsurveillance','pharmacyHandoverReport')}" class="ph-filter-bar ph-report-filters ph-pharmacy-date-link"><label>From <input type="date" name="fromDate"/></label><label>To <input type="date" name="toDate"/></label><button type="submit">View pharmacy handovers</button></form>
<h3 id="pending-pharmacy-handovers">Pending pharmacy team assignments</h3>
<% if(!handovers){%><p>No pending pharmacy handover signature is assigned to you at this login location.</p><%}else{%>
<div class="ph-table-scroll"><table class="ph-table"><thead><tr><th>Submitted</th><th>Age</th><th>Pharmacy</th><th>Shift</th><th>Items</th><th>Outgoing team</th><th>Receiving team</th><th>Action</th></tr></thead><tbody>
<% def signImgs = org.openmrs.api.context.Context.getService(org.openmrs.util.OpenmrsClassLoader.getInstance().loadClass('org.openmrs.module.phsurveillance.api.PatienthandoverService')).getHandoverSignImagesFor('PHARMACY', handovers*.uuid)
   def sigOf = { key, role, parts -> def ids = (parts ?: []).findAll { it.role == role }*.person*.personId; (signImgs[key] ?: [:]).findAll { k, v -> ids.contains(k) } } %><%handovers.eachWithIndex{h,rowIndex-> def assigned=h.receivingProvider?.person?.personId==currentPersonId; def action=signatureActions[h.uuid]%>
<tr><td>${h.dateSubmitted?ui.formatDatePretty(h.dateSubmitted):''}</td><td>${ages[h.uuid]}</td><td>${h.pharmacyName}</td><td>${h.shift}</td><td>${h.items?.size()?:0}</td>
<td><%if(h.participants){h.participants.findAll{it.role=='OUTGOING'}.each{p->%><div>${p.person?.personName} &mdash; ${p.signed?'Signed':'Pending signature'}</div><%}}else{%>${h.creator?.person?.personName?:h.creator?.username}<%}%><strong>${senderProgress[h.uuid]}</strong>${ ui.includeFragment("phsurveillance", "signatureStrip", [images: sigOf(h.uuid, 'OUTGOING', h.participants), compact: true]) }</td>
<td><%if(h.participants){h.participants.findAll{it.role=='RECEIVING'}.each{p->%><div>${p.person?.personName} &mdash; ${p.signed?'Received':'Pending signature'}</div><%}}else{%>${h.receivingProvider?.name?:'Unassigned'}<%}%><strong>${receiverProgress[h.uuid]}</strong>${ ui.includeFragment("phsurveillance", "signatureStrip", [images: sigOf(h.uuid, 'RECEIVING', h.participants), compact: true]) }</td>
<td><button type="button" onclick="togglePendingItems('pending-items-${rowIndex}')">View items</button>
<%if(h.participants){%><details class="ph-members-details"><summary>Signatures</summary><div class="ph-team-popover ph-team-popover-wide"><button type="button" class="ph-team-popover-close" onclick="this.closest('details').removeAttribute('open')">Close</button>${ ui.includeFragment("phsurveillance", "teamSignatures", [type: "PHARMACY", key: h.uuid, team: h.participants as List, open: !h.acknowledged && !h.cancelled, id: 'team-' + rowIndex]) }</div></details><%}%>
<%if(action){%><span class="ph-sign-group"><form method="post" class="ph-inline-form" onsubmit="return confirm('Record your ${action.toLowerCase()} team signature?')"><input type="hidden" name="signHandoverUuid" value="${h.uuid}"/><button type="submit">${action=='OUTGOING'?'Sign as a sender':'Sign as a receiver'}</button></form>${ ui.includeFragment("phsurveillance", "signOptions", [type: "PHARMACY", key: h.uuid, personId: currentPersonId, signed: false, open: !h.acknowledged && !h.cancelled]) }</span>
<%}else if(!h.participants && !h.acknowledged && canReceive && assigned){%><form method="post" class="ph-inline-form" onsubmit="return confirm('Mark this pharmacy handover as received?')"><input type="hidden" name="receiveHandoverUuid" value="${h.uuid}"/><button type="submit">Mark as received</button></form>
<%}else if(h.participants && !h.allSigned('OUTGOING')){%><span>Waiting for sending team</span><%}%>
<%def mayModify=h.creator?.userId==outgoingUser?.userId || canManagePharmacy; if(mayModify){%>
<div class="ph-action-buttons"><%if(!h.participants.any{it.role=='RECEIVING'&&it.signed}){%><button type="button" onclick="document.getElementById('edit-handover-${rowIndex}').showModal()">Edit handover</button><%}%><%if(h.participants.any{!it.signed}){%><button type="button" onclick="document.getElementById('edit-team-${rowIndex}').showModal()">Edit team members</button><%}%></div>
<dialog id="edit-handover-${rowIndex}" class="ph-edit-dialog ph-pharmacy-items-dialog"><form method="post"><input type="hidden" name="editPharmacyHandoverUuid" value="${h.uuid}"/><input type="hidden" name="editMode" value="handover"/><div class="ph-dialog-header"><h3>Edit handover</h3><button type="button" class="ph-dialog-close" onclick="this.closest('dialog').close()" aria-label="Close">&times;</button></div><p>Change the shift and choose the stock lines included in this pending handover.</p><label>Shift<select name="shift" required><option value="DAY" ${h.shift=='DAY'?'selected':''}>DAY</option><option value="NIGHT" ${h.shift=='NIGHT'?'selected':''}>NIGHT</option></select></label><fieldset class="ph-edit-stock-list"><legend>Selected stock items</legend><%def availableForEdit=editBalances[h.pharmacyLocationId]?:[]; if(!availableForEdit){%><p>No currently available stock lines were found for this pharmacy.</p><%}else{availableForEdit.each{b->def alreadySelected=h.items.any{it.inventoryBalanceId==b.inventoryBalanceId};%><label class="ph-edit-stock-option"><input type="checkbox" name="editBalanceIds" value="${b.inventoryBalanceId}" ${alreadySelected?'checked="checked"':''}/><span><strong>${b.item?.name?:''}</strong><small>Code: ${b.item?.code?:'-'} &nbsp; Batch: ${b.batchNumber?:'-'} &nbsp; Expiry: ${b.expiryDate?ui.formatDatePretty(b.expiryDate):'-'} &nbsp; Available: ${b.quantityOnHand}</small></span></label><%}}%></fieldset><label class="ph-edit-reason">Reason for change<textarea name="editReason" required maxlength="1000"></textarea></label><div class="ph-dialog-actions"><button type="button" class="cancel" onclick="this.closest('dialog').close()">Close</button><button type="submit">Save handover</button></div></form></dialog>
<dialog id="edit-team-${rowIndex}" class="ph-edit-dialog ph-team-dialog"><form method="post"><input type="hidden" name="editPharmacyHandoverUuid" value="${h.uuid}"/><input type="hidden" name="editMode" value="team"/><div class="ph-dialog-header"><h3>Edit team members</h3><button type="button" class="ph-dialog-close" onclick="this.closest('dialog').close()" aria-label="Close">&times;</button></div><p>Signed members remain in the handover audit record. Unsigned assignments can be replaced.</p><fieldset><legend>Sending team</legend><div id="editSenders-${rowIndex}"><%h.participants.findAll{it.role=='OUTGOING'}.each{p-> def provider=providers.find{it.person?.personId==p.person?.personId}; if(p.signed){%><div class="ph-team-row ph-signed-member"><span>${p.person?.personName}</span><strong>Signed</strong></div><%}else if(provider){%><div class="ph-team-row"><input type="text" list="pharmacyProviderChoices" value="${provider.name}" onchange="syncProviderId(this)" required/><input type="hidden" name="outgoingProviderIds" value="${provider.providerId}"/><button type="button" onclick="removeProviderRow(this)">Remove</button></div><%}}%></div><button type="button" onclick="addProviderRow('editSenders-${rowIndex}','outgoingProviderIds',false)">Add sender</button></fieldset><fieldset><legend>Receiving team</legend><div id="editReceivers-${rowIndex}"><%h.participants.findAll{it.role=='RECEIVING'}.each{p-> def provider=providers.find{it.person?.personId==p.person?.personId}; if(p.signed){%><div class="ph-team-row ph-signed-member"><span>${p.person?.personName}</span><strong>Signed</strong></div><%}else if(provider){%><div class="ph-team-row"><input type="text" list="pharmacyProviderChoices" value="${provider.name}" onchange="syncProviderId(this)" required/><input type="hidden" name="receivingProviderIds" value="${provider.providerId}"/><button type="button" onclick="removeProviderRow(this)">Remove</button></div><%}}%></div><button type="button" onclick="addProviderRow('editReceivers-${rowIndex}','receivingProviderIds',true)">Add receiver</button></fieldset><label>Reason for change<textarea name="editReason" required maxlength="1000"></textarea></label><div class="ph-dialog-actions"><button type="button" class="cancel" onclick="this.closest('dialog').close()">Close</button><button type="submit">Save team members</button></div></form></dialog>
<%}%>
<%if(mayModify){%><details class="ph-edit-panel"><summary>Cancel handover</summary><form method="post" onsubmit="return confirm('Cancel this pharmacy handover?')"><input type="hidden" name="cancelPharmacyHandoverUuid" value="${h.uuid}"/><label>Reason<input name="cancellationReason" required maxlength="1000"/></label><button class="ph-cancel-button">Cancel handover</button></form></details><%}%></td></tr>
<tr id="pending-items-${rowIndex}" class="ph-handover-detail-row" style="display:none"><td colspan="8"><div class="ph-handover-detail"><h4>Handed stock items</h4><table class="ph-table ph-compact-table"><thead><tr><th>Item</th><th>Code</th><th>Batch</th><th>Expiry date</th><th>Handed quantity</th></tr></thead><tbody>
<%h.items.each{i->%><tr><td>${i.itemName}</td><td>${i.itemCode?:'-'}</td><td>${i.batchNumber?:'-'}</td><td>${i.expiryDate?ui.formatDatePretty(i.expiryDate):'-'}</td><td><strong>${i.availableQuantity}</strong></td></tr><%}%>
</tbody></table></div></td></tr>
<%}%></tbody></table></div>
${ui.includeFragment("phsurveillance","pagination",[pageName:"pharmacyHandover",pageParameter:"handoverPage",currentPage:pharmacyHandoverCurrentPage,totalPages:pharmacyHandoverTotalPages,totalItems:pharmacyHandoverTotalItems,itemLabel:"handover"])}
<%}%>

<%if(canCreate){%>
<p class="ph-location-card"><strong>Outgoing staff:</strong> ${outgoingUser?.person?.personName ?: outgoingUser?.username}</p>
<form method="get" class="ph-make-control-row" action="${ui.pageLink('phsurveillance','pharmacyHandover')}">
<label><strong>Pharmacy location:</strong></label><select name="pharmacyLocationId" required><option value="">Select pharmacy</option>
<% locations.each{p->%><option value="${p.pharmacyLocationId}" ${selected?.pharmacyLocationId==p.pharmacyLocationId?'selected="selected"':''}>${p.name}${p.mainStore?' - Main Store':''}</option><%}%>
</select><input type="submit" value="Load Items"/></form>
<% if(selected!=null){%><h3>Available Stock at ${selected.name}</h3>
<% if(!balances){%><p>No available stock found.</p><%}else{%>
<form method="post" id="pharmacyHandoverForm" onsubmit="return confirmPharmacyHandover(this)">
<input type="hidden" name="pharmacyLocationId" value="${selected.pharmacyLocationId}"/>
<div class="ph-make-control-row"><div class="ph-shift-control"><label><strong>Shift:</strong></label><select name="shift" required><option value="">Select shift</option><option value="DAY">Day</option><option value="NIGHT">Night</option></select></div>
<fieldset class="ph-team-builder"><legend>Outgoing team</legend>${ ui.includeFragment("phsurveillance", "signMethodChoice") }<div id="newOutgoingTeam"></div><button type="button" onclick="addProviderRow('newOutgoingTeam','outgoingProviderIds',false)">Add sender</button></fieldset><fieldset class="ph-team-builder"><legend>Receiving team</legend><div id="newReceivingTeam"><div class="ph-team-row"><input type="text" list="pharmacyProviderChoices" class="ph-provider-search" placeholder="Type provider name" onchange="syncProviderId(this)" required/><input type="hidden" name="receivingProviderIds"/><button type="button" onclick="removeProviderRow(this)">Remove</button></div></div><button type="button" onclick="addProviderRow('newReceivingTeam','receivingProviderIds',true)">Add receiver</button></fieldset></div>
<section class="ph-pharmacy-selection ph-stockpick">
<div class="ph-stockpick-head"><div><h3>Stock items to hand over</h3><p class="ph-hint">Tick the lines to hand over. Click a row to tick it, hold <kbd>Shift</kbd> to tick a whole range, or search then <em>Tick all shown</em>.</p></div>
<div class="ph-stockpick-count"><strong id="stockSelected">0</strong><span>of ${balances.size()} selected</span></div></div>
<div class="ph-stockpick-tools">
<input type="search" id="stockSearch" placeholder="Search item, code or batch" oninput="stockFilter()" autocomplete="off"/>
<div class="ph-stockpick-chips" role="group" aria-label="Show">
<button type="button" class="is-on" data-show="all" onclick="stockShow(this)">All</button>
<button type="button" data-show="soon" onclick="stockShow(this)">Expiring in 90 days</button>
<button type="button" data-show="expired" onclick="stockShow(this)">Expired</button>
<button type="button" data-show="ticked" onclick="stockShow(this)">Ticked</button></div>
<button type="button" class="ph-btn-secondary" onclick="stockTick(true)">Tick all shown</button>
<button type="button" class="ph-btn-secondary" onclick="stockTick(false)">Untick all shown</button></div>
<div class="ph-stockpick-list"><table class="ph-table ph-stockpick-table"><thead><tr><th class="ph-stockpick-box"><input type="checkbox" id="stockAll" title="Tick or untick all shown" onclick="stockTick(this.checked)"/></th><th>Item</th><th>Code</th><th>Batch</th><th>Expiry date</th><th class="num">Available</th></tr></thead><tbody id="stockRows">
<% def today=new Date(); def soon=new Date(today.time+90L*24*3600*1000)
balances.each{b-> def exp=b.expiryDate; def state=exp==null?'':(exp.before(today)?'expired':(exp.before(soon)?'soon':''))%>
<tr data-state="${state}" data-text="${ui.escapeAttribute(((b.item?.name?:'')+' '+(b.item?.code?:'')+' '+(b.batchNumber?:'')).toLowerCase())}"><td class="ph-stockpick-box"><input type="checkbox" name="handoverBalanceId" value="${b.inventoryBalanceId}" onchange="stockCount()" aria-label="${ui.escapeAttribute(b.item?.name?:'')}"/></td>
<td><strong>${ui.escapeHtml(b.item?.name?:'')}</strong></td><td>${ui.escapeHtml(b.item?.code?:'-')}</td><td>${ui.escapeHtml(b.batchNumber?:'-')}</td>
<td>${exp?ui.formatDatePretty(exp):'-'}<%if(state=='expired'){%> <span class="ph-stockpick-tag is-expired">expired</span><%}else if(state=='soon'){%> <span class="ph-stockpick-tag is-soon">soon</span><%}%></td><td class="num"><strong>${b.quantityOnHand}</strong></td></tr>
<%}%></tbody></table><p class="ph-hint ph-stockpick-empty" id="stockEmpty" hidden>No stock line matches.</p></div>
<div class="ph-stockpick-bar"><span id="stockBarText">No item ticked yet.</span>
<button type="submit" name="submitMode" value="selected">Submit ticked items</button>
<button type="submit" name="submitMode" value="all" class="ph-btn-secondary" formnovalidate>Submit all ${balances.size()} available items</button></div>
</section></form><%}%><%}%>
<%}%></div>
<script>
var stockMode='all';
function stockRows(){return document.querySelectorAll('#stockRows tr');}
function stockVisible(r){return r.style.display!=='none';}
function stockFilter(){var q=(document.getElementById('stockSearch').value||'').trim().toLowerCase(),shown=0;stockRows().forEach(function(r){var box=r.querySelector('input'),ok=(!q||r.getAttribute('data-text').indexOf(q)>=0)&&(stockMode==='all'||(stockMode==='ticked'?box.checked:r.getAttribute('data-state')===stockMode));r.style.display=ok?'':'none';if(ok)shown++;});document.getElementById('stockEmpty').hidden=shown>0;stockCount();}
function stockShow(b){stockMode=b.getAttribute('data-show');b.parentNode.querySelectorAll('button').forEach(function(x){x.classList.toggle('is-on',x===b);});stockFilter();}
function stockTick(on){stockRows().forEach(function(r){if(stockVisible(r))r.querySelector('input').checked=on;});stockCount();}
function stockCount(){var all=stockRows(),n=0,vis=0,visOn=0;all.forEach(function(r){var c=r.querySelector('input').checked;if(c)n++;r.classList.toggle('is-ticked',c);if(stockVisible(r)){vis++;if(c)visOn++;}});document.getElementById('stockSelected').textContent=n;var a=document.getElementById('stockAll');a.checked=vis>0&&visOn===vis;a.indeterminate=visOn>0&&visOn<vis;document.getElementById('stockBarText').textContent=n?n+' item'+(n===1?'':'s')+' ticked':'No item ticked yet.';}
(function(){var body=document.getElementById('stockRows'),last=null;if(!body)return;body.addEventListener('click',function(e){var r=e.target.closest('tr');if(!r)return;var box=r.querySelector('input');if(e.target!==box)box.checked=!box.checked;var rows=Array.prototype.slice.call(stockRows());if(e.shiftKey&&last!==null){var a=rows.indexOf(last),b=rows.indexOf(r),lo=Math.min(a,b),hi=Math.max(a,b);for(var k=lo;k<=hi;k++)if(stockVisible(rows[k]))rows[k].querySelector('input').checked=box.checked;}last=r;stockCount();});})();
function confirmPharmacyHandover(f){var m=document.activeElement&&document.activeElement.value;var n=f.querySelectorAll('input[name=handoverBalanceId]:checked').length;if(m!=='all'&&!n){alert('Tick at least one item.');return false;}if(m==='all')f.querySelectorAll('input[name=handoverBalanceId]').forEach(function(x){x.checked=false;});return confirm(m==='all'?'Submit all available pharmacy items?':'Submit the '+n+' ticked item'+(n===1?'':'s')+'?');}
document.addEventListener('DOMContentLoaded',function(){if(document.getElementById('stockRows'))stockCount();});
</script>
