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

/** Group saved plots without changing the walking route. Coordinates are scoped to each block. */
record FieldDesignLayout(List<Block> blocks,int total,int complete) {
    record Position(int row,int column) {}
    record Tile(String id,String number,String accession,int saved,int target,Position position) {
        boolean complete() { return saved>=target; }
    }
    record Block(String name,List<Tile> tiles,int complete,boolean positioned) {}

    static FieldDesignLayout build(List<FieldRoute.Stop> stops) throws JSONException {
        Map<String,List<Tile>> groups=new LinkedHashMap<>();
        for(FieldRoute.Stop stop:stops) {
            FieldPlan.Plot plot=stop.plot();
            JSONObject fields=new JSONObject(plot.metadata().isEmpty()?"{}":plot.metadata());
            String group=FieldPlan.fieldValue(fields,"block","block_number","block_id");
            String number=FieldPlan.fieldValue(fields,"plot_number");
            Position position=position(FieldPlan.fieldValue(fields,"row"),FieldPlan.fieldValue(fields,"column","col"));
            groups.computeIfAbsent(group,k->new ArrayList<>()).add(new Tile(plot.id(),
                    number.isEmpty()?plot.id():number,FieldPlan.fieldValue(fields,"accession","accession_id"),stop.captured(),Math.max(1,fields.optInt("target_images",1)),
                    position));
        }
        List<Block> blocks=new ArrayList<>();
        int complete=0;
        for(Map.Entry<String,List<Tile>> group:groups.entrySet()) {
            List<Tile> tiles=group.getValue();
            int done=(int)tiles.stream().filter(Tile::complete).count();
            complete+=done;
            Set<Position> seen=new HashSet<>();
            boolean positioned=tiles.stream().allMatch(tile->tile.position()!=null && seen.add(tile.position()));
            if(positioned)tiles.sort(Comparator.comparingInt((Tile t)->t.position().row())
                    .thenComparingInt(t->t.position().column()));
            blocks.add(new Block(group.getKey(),tiles,done,positioned));
        }
        return new FieldDesignLayout(blocks,stops.size(),complete);
    }

    private static Position position(String row,String column) {
        if(row.isEmpty() || column.isEmpty())return null;
        try {
            int r=Integer.parseInt(row), c=Integer.parseInt(column);
            return r>=0 && c>=0?new Position(r,c):null;
        } catch(NumberFormatException ignored) { return null; }
    }

}
