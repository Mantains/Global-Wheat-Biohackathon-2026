package org.globalwheat.field;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONException;
import org.json.JSONObject;

/** Display order is independent of the sampling route. A band is at most one screen wide. */
record FieldDesignLayout(List<Band> bands,int total,int complete) {
    record Position(int row,int column) {}
    record Tile(String id,String number,int saved,int target,Position position,boolean current) {
        boolean complete() { return saved>=target; }
    }
    record Block(String name,int total,int complete,boolean positioned) {}
    record Band(Block block,boolean first,int row,int firstColumn,Tile[] tiles) {}

    static FieldDesignLayout build(List<FieldRoute.Stop> stops,String current,int columns) throws JSONException {
        if(columns<1)throw new IllegalArgumentException("Expected at least one display column");
        Map<String,List<Tile>> groups=new LinkedHashMap<>();
        for(FieldRoute.Stop stop:stops) {
            FieldPlan.Plot plot=stop.plot();
            JSONObject fields=new JSONObject(plot.metadata().isEmpty()?"{}":plot.metadata());
            String group=FieldPlan.fieldValue(fields,"block","block_number","block_id");
            String number=FieldPlan.fieldValue(fields,"plot_number");
            Position position=position(FieldPlan.fieldValue(fields,"row"),FieldPlan.fieldValue(fields,"column","col"));
            groups.computeIfAbsent(group,k->new ArrayList<>()).add(new Tile(plot.id(),
                    number.isEmpty()?plot.id():number,stop.captured(),Math.max(1,fields.optInt("target_images",1)),
                    position,plot.id().equals(current)));
        }
        List<Band> bands=new ArrayList<>();
        int complete=0;
        for(Map.Entry<String,List<Tile>> group:groups.entrySet()) {
            List<Tile> tiles=group.getValue();
            int done=(int)tiles.stream().filter(Tile::complete).count();
            complete+=done;
            Set<Position> seen=new HashSet<>();
            boolean positioned=tiles.stream().allMatch(tile->tile.position()!=null && seen.add(tile.position()));
            Block block=new Block(group.getKey(),tiles.size(),done,positioned);
            if(positioned) addPositioned(bands,block,tiles,columns);
            else for(int i=0;i<tiles.size();i+=columns) {
                Tile[] cells=new Tile[columns];
                for(int j=0;j<columns && i+j<tiles.size();j++)cells[j]=tiles.get(i+j);
                bands.add(new Band(block,i==0,0,0,cells));
            }
        }
        return new FieldDesignLayout(bands,stops.size(),complete);
    }

    private static Position position(String row,String column) {
        if(row.isEmpty() || column.isEmpty())return null;
        try {
            int r=Integer.parseInt(row), c=Integer.parseInt(column);
            return r>=0 && c>=0?new Position(r,c):null;
        } catch(NumberFormatException ignored) { return null; }
    }

    private static void addPositioned(List<Band> bands,Block block,List<Tile> tiles,int width) {
        tiles.sort(Comparator.comparingInt((Tile t)->t.position().row()).thenComparingInt(t->t.position().column()));
        int origin=tiles.stream().mapToInt(t->t.position().column()).min().getAsInt();
        Band band=null;
        for(Tile tile:tiles) {
            Position pos=tile.position();
            int first=pos.column()-(pos.column()-origin)%width;
            // Allocate only bands that contain a plot, even for sparse field coordinates.
            if(band==null || band.row()!=pos.row() || band.firstColumn()!=first) {
                band=new Band(block,band==null,pos.row(),first,new Tile[width]);
                bands.add(band);
            }
            band.tiles()[pos.column()-first]=tile;
        }
    }
}
