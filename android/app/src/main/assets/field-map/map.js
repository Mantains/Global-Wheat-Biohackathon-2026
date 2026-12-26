'use strict';
const zh = new URLSearchParams(location.search).get('lang') === 'zh';
const t = (en,cn) => zh ? cn : en;
const el = id => document.getElementById(id);
document.documentElement.lang = zh ? 'zh-CN' : 'en';
for (const [id,en,cn] of [
    ['find','Find','查找'],['fit','Fit field','全田概览'],['current','Current plot','当前小区'],
    ['pending','No photos','未采集'],['partial','In progress','采集中'],['done','Complete','已完成']
]) el(id).textContent = t(en,cn);
const query = el('query');
query.placeholder = t('Plot ID, number or accession','小区 ID、编号或材料');
query.setAttribute('aria-label',query.placeholder);
const mapLabel = t('Field layout','田块布局');
el('map').setAttribute('aria-label',mapLabel);
el('summary').textContent = t('Loading field…','正在加载田块…');
const map = L.map('map',{crs:L.CRS.Simple,minZoom:-24,maxZoom:2,zoomSnap:0.25,
    zoomControl:false,attributionControl:false,preferCanvas:true,maxBoundsViscosity:0.8});
const zoom = L.control.zoom({zoomInTitle:t('Zoom in','放大'),zoomOutTitle:t('Zoom out','缩小')}).addTo(map);
el('controls').append(zoom.getContainer());
const blockName = block => block.name ? t('Block ','区组 ')+block.name : t('Plots','小区');
const center = p => [-(p.minY+p.maxY)/2,(p.minX+p.maxX)/2];
let field, currentPlot, bounds, highlight, currentMarker;

// A long plot label or the keyboard can change the map viewport independently of the window.
if (window.ResizeObserver) {
    new ResizeObserver(() => map.invalidateSize({animate:false})).observe(el('map'));
}

function fit() {
    if (bounds) map.fitBounds(bounds,{padding:[12,12],maxZoom:0,animate:false});
}

function selectPlot(p,focus) {
    if (!p) return;
    if (focus) map.setView(center(p),Math.max(0,map.getZoom()),{animate:false});
    if (highlight) highlight.remove();
    highlight = L.rectangle([[-p.minY,p.minX],[-p.maxY,p.maxX]],{
        interactive:false,color:'#174d38',weight:3,fill:false
    }).addTo(map);
    const position = p.block.positioned
        ? t('Row ','行 ')+p.row+t(' · Column ',' · 列 ')+p.col
        : t('Sampling order ','采集顺序 ')+p.order;
    const id = p.id === p.number ? '' : ' ('+p.id+')';
    el('selection').textContent = [blockName(p.block),t('Plot ','小区 ')+p.number+id,position,
        p.accession ? t('Accession ','材料 ')+p.accession : '',
        p.saved+'/'+p.target+t(' photos',' 张照片'),p === currentPlot ? el('current').textContent : ''].filter(Boolean).join(' · ');
}

map.on('click',event => {
    if (!field) return;
    const x = event.latlng.lng, y = -event.latlng.lat;
    const hits = field.plotTree.search({minX:x,maxX:x,minY:y,maxY:y});
    if (hits.length) selectPlot(hits[0],CELL_W * map.getZoomScale(map.getZoom(),0) < 30);
});

el('fit').onclick = fit;
el('current').onclick = () => selectPlot(currentPlot,true);
function clearMatches() { el('matches').replaceChildren(); el('matches').hidden = true; }
query.oninput = clearMatches;
query.onkeydown = event => { if (event.key === 'Escape') clearMatches(); };
function choose(p) { clearMatches(); query.blur(); selectPlot(p,true); }
el('search').onsubmit = event => {
    event.preventDefault();
    clearMatches();
    if (!field || !query.value.trim()) return;
    const needle = query.value.trim().toLowerCase();
    const matches = field.plots.filter(p => p.id.toLowerCase() === needle || p.number.toLowerCase() === needle
        || (p.accession && p.accession.toLowerCase() === needle));
    // A unique ID must stay reachable even if a shared accession has over 30 hits.
    const exact = field.byId.get(query.value.trim()) || matches.find(p => p.id.toLowerCase() === needle);
    if (exact && matches[0] !== exact) matches.unshift(...matches.splice(matches.indexOf(exact),1));
    if (matches.length === 1) { choose(matches[0]); return; }
    const panel = el('matches');
    panel.hidden = false;
    if (!matches.length) { panel.textContent = t('No matching plot','没有匹配的小区'); return; }
    // Duplicate printed numbers are common in block designs. Present their unique IDs.
    for (const p of matches.slice(0,30)) {
        const button = document.createElement('button');
        button.textContent = blockName(p.block)+' · '+p.number+(p.id===p.number?'':' ('+p.id+')')
            +(p.accession?' · '+p.accession:'');
        button.onclick = () => choose(p);
        panel.append(button);
    }
    if (matches.length > 30) panel.append(t('Find a plot by its full ID for more matches.','请输入完整 ID 来查找其余小区。'));
};
async function load() {
    const response = await fetch('design.json',{cache:'no-store'});
    if (!response.ok) throw new Error('design');
    const data = await response.json();
    el('summary').textContent = data.complete+'/'+data.total+t(' plots complete',' 个小区已完成');
    el('current').hidden = !data.current;
    if (!data.total) return;
    field = arrange(data);
    bounds = L.latLngBounds([[-field.height,0],[0,field.width]]);
    fit();
    map.setMinZoom(Math.min(0,map.getZoom()-1));
    map.setMaxBounds(bounds.pad(0.5));
    new FieldTiles({minZoom:-24,maxZoom:2,bounds,keepBuffer:1}).addTo(map);
    currentPlot = field.byId.get(data.current);
    if (currentPlot) {
        currentMarker = L.circleMarker(center(currentPlot),{radius:5,weight:2,interactive:false,
            color:'#fff',fillColor:'#184d39',fillOpacity:1}).addTo(map);
        // Keep the overview locator visible without covering close-up labels.
        const updateMarker = () => currentMarker.setRadius(map.getZoom() < -1 ? 5 : 2);
        map.on('zoomend',updateMarker);
        updateMarker();
        selectPlot(currentPlot,false);
    } else el('selection').textContent = t('Tap a plot to see its photo count.','点选小区查看照片数量。');
}
load().catch(() => {el('summary').textContent = t('Could not open this field design.','无法打开此田间设计。');});
