// Layout uses Leaflet's flat pixel space at zoom 0. Large numeric gaps get one empty slot.
const CELL_W = 100, CELL_H = 60, HEADER = 34, GAP = 22;
const fills = ['#dce6df', '#ecc071', '#73b889'];
function axis(values) {
    const indices = new Map();
    let previous, index = 0;
    for (const value of [...new Set(values)].sort((a,b) => a-b)) {
        if (previous !== undefined) index += value === previous + 1 ? 1 : 2;
        indices.set(value, index);
        previous = value;
    }
    return {indices, length: index + 1};
}

function arrange(data) {
    const blocks = [], plots = [], byId = new Map();
    let area = 0, widest = 0;
    for (const block of data.blocks) {
        const rows = block.positioned ? axis(block.plots.map(p => p.row)) : null;
        const cols = block.positioned ? axis(block.plots.map(p => p.col)) : null;
        const columns = cols ? cols.length : Math.ceil(Math.sqrt(block.plots.length * CELL_H / CELL_W));
        const countRows = rows ? rows.length : Math.ceil(block.plots.length / columns);
        const width = columns * CELL_W, height = HEADER + countRows * CELL_H;
        area += (width + GAP) * (height + GAP);
        widest = Math.max(widest, width);
        blocks.push({block, rows, cols, columns, width, height});
    }
    const wrap = Math.max(widest, Math.sqrt(area));
    let x = 0, y = 0, shelf = 0, width = 0;
    for (const box of blocks) {
        if (x && x + box.width > wrap) { x = 0; y += shelf + GAP; shelf = 0; }
        Object.assign(box, {minX:x, minY:y, maxX:x+box.width, maxY:y+box.height});
        box.block.plots.forEach((p, i) => {
            const col = box.cols ? box.cols.indices.get(p.col) : i % box.columns;
            const row = box.rows ? box.rows.indices.get(p.row) : Math.floor(i / box.columns);
            const left = x + col*CELL_W, top = y + HEADER + row*CELL_H;
            Object.assign(p, {minX:left+2, minY:top+2, maxX:left+CELL_W-2, maxY:top+CELL_H-2,
                block:box.block, order:i+1, status:p.saved >= p.target ? 2 : Number(p.saved > 0)});
            plots.push(p);
            byId.set(p.id, p);
        });
        shelf = Math.max(shelf, box.height);
        width = Math.max(width, x + box.width);
        x += box.width + GAP;
    }
    const height = y + shelf;
    // At overview zoom draw one cached raster. Its memory bound is independent of plot count.
    const overview = document.createElement('canvas');
    const scale = Math.min(1, 1500/Math.max(1,width,height));
    overview.width = Math.max(1,Math.ceil(width*scale));
    overview.height = Math.max(1,Math.ceil(height*scale));
    const ctx = overview.getContext('2d');
    for (const p of plots) {
        ctx.fillStyle = fills[p.status];
        ctx.fillRect(p.minX*scale, p.minY*scale, Math.max(1,(p.maxX-p.minX)*scale), Math.max(1,(p.maxY-p.minY)*scale));
    }
    return {plots, byId, plotTree:new RBush().load(plots), blockTree:new RBush().load(blocks),
        width, height, overview};
}

// Keep block names legible when the natural header is smaller than the screen font.
function overviewLabels(ctx,bounds,scale) {
    for (const box of field.blockTree.search(bounds)) {
        if (box.width*scale < 85 || box.height*scale < 42) continue;
        ctx.save();
        ctx.translate(box.minX,box.minY);
        ctx.scale(1/scale,1/scale);
        ctx.font = 'bold 13px sans-serif';
        const label = blockName(box.block)+' · '+box.block.complete+'/'+box.block.plots.length;
        const maxWidth = Math.min(box.width*scale,ctx.measureText(label).width+10);
        ctx.fillStyle = '#e0eadf';
        ctx.fillRect(0,0,maxWidth,19);
        ctx.fillStyle = '#294c3a';
        ctx.fillText(label,5,14,maxWidth-9);
        ctx.restore();
    }
}

const FieldTiles = L.GridLayer.extend({
    createTile(coords) {
        const tile = document.createElement('canvas');
        const size = this.getTileSize().x, dpr = Math.min(2,window.devicePixelRatio || 1);
        tile.width = tile.height = size*dpr;
        const ctx = tile.getContext('2d'), scale = 2 ** coords.z;
        const left = coords.x*size, top = coords.y*size;
        const bounds = {minX:left/scale, minY:top/scale, maxX:(left+size)/scale, maxY:(top+size)/scale};
        ctx.scale(dpr,dpr);
        ctx.translate(-left,-top);
        ctx.scale(scale,scale);
        if (CELL_W*scale < 9) {
            ctx.drawImage(field.overview,0,0,field.width,field.height);
            overviewLabels(ctx,bounds,scale);
            return tile;
        }
        for (const box of field.blockTree.search(bounds)) {
            ctx.fillStyle = '#e0eadf';
            ctx.fillRect(box.minX,box.minY,box.width,HEADER);
            if (CELL_W*scale >= 48) {
                ctx.fillStyle = '#294c3a';
                ctx.font = 'bold 16px sans-serif';
                ctx.fillText(blockName(box.block)+' · '+box.block.complete+'/'+box.block.plots.length,
                    box.minX+6,box.minY+23,box.width-10);
            }
        }
        for (const p of field.plotTree.search(bounds)) {
            ctx.fillStyle = fills[p.status];
            ctx.fillRect(p.minX,p.minY,p.maxX-p.minX,p.maxY-p.minY);
            if (CELL_W*scale < 48) continue;
            ctx.fillStyle = '#153829';
            ctx.font = 'bold 18px sans-serif';
            ctx.fillText(p.number,p.minX+7,p.minY+23,CELL_W-20);
            ctx.font = '15px sans-serif';
            ctx.fillText(p.saved+'/'+p.target+(p.status === 2 ? ' ✓' : ''),p.minX+7,p.minY+45,CELL_W-20);
        }
        if (CELL_W*scale < 48) overviewLabels(ctx,bounds,scale);
        return tile;
    }
});
