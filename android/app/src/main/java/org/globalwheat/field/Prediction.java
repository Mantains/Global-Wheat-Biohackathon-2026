package org.globalwheat.field;

import org.json.*;
import java.util.*;

final class Prediction {
    final List<Head> heads = new ArrayList<>();
    final String model;
    final String warnings;
    record Head(int idx, float x, float y, float w, float h, Double score, String mask) {}

    Prediction(String json, int width, int height) throws JSONException {
        JSONObject root = new JSONObject(json);
        model = root.getString("model");
        JSONArray messages = root.optJSONArray("warnings");
        warnings = messages == null || messages.length() == 0 ? "" : messages.toString();
        JSONArray objects = root.getJSONArray("objects");
        for (int i = 0; i < objects.length(); i++) {
            JSONObject obj = objects.getJSONObject(i);
            JSONArray b = obj.getJSONArray("bbox");
            if (b.length() != 4) throw new JSONException("bbox 维度错误");
            String mask = null;
            if (!obj.isNull("rle")) {
                JSONObject rle = obj.getJSONObject("rle");
                JSONArray size = rle.getJSONArray("size");
                if (size.getInt(0) != height || size.getInt(1) != width)
                    throw new JSONException("掩膜与照片尺寸不符");
                mask = rle.getString("counts");
                decode(mask, width, height, null, 0);
            }
            heads.add(new Head(obj.getInt("idx"), (float)b.getDouble(0), (float)b.getDouble(1),
                    (float)b.getDouble(2), (float)b.getDouble(3),
                    obj.isNull("score") ? null : obj.getDouble("score"), mask));
        }
    }

    // COCO stores signed, 5-bit groups and deltas against the run two places back.
    // Foreground runs traverse columns, while Android's pixel buffer traverses rows.
    static void decode(String s, int w, int h, int[] pixels, int color) {
        runs(s,w,h,pixels,color,-1,null);
    }
    // A precise mask hit wins over an overlapping box. Use the closest box center in gaps.
    static int pick(List<Head> heads,int height,float x,float y) {
        int selected=-1;
        double best=Double.POSITIVE_INFINITY;
        for(Head head:heads) {
            if(head.mask()!=null && runs(head.mask(),0,height,null,0,(int)x*height+(int)y,null))return head.idx();
            if(x<head.x() || y<head.y() || x>=head.x()+head.w() || y>=head.y()+head.h())continue;
            double distance=Math.hypot(x-head.x()-head.w()/2,y-head.y()-head.h()/2);
            if(distance<best){best=distance;selected=head.idx();}
        }
        return selected;
    }
    static BitSet maskBits(String counts,int width,int height) {
        BitSet bits=new BitSet();
        runs(counts,width,height,null,0,-1,bits);
        return bits;
    }
    private static boolean runs(String s,int w,int h,int[] pixels,int color,int probe,BitSet bits) {
        int position = 0, previous = 0, older = 0, run = 0;
        for (int p = 0; p < s.length(); run++) {
            int value = 0, shift = 0, c;
            do {
                if (p == s.length() || shift >= 30) throw invalid();
                c = s.charAt(p++) - 48;
                if (c < 0 || c > 63) throw invalid();
                value |= (c & 31) << shift;
                shift += 5;
            } while ((c & 32) != 0);
            if ((c & 16) != 0) value |= -1 << shift;
            if (run > 2) value += older;
            if (value < 0 || (probe<0 && value > w*h - position)) throw invalid();
            older = previous;
            previous = value;
            int end = position + value;
            if (probe>=0 && probe<end)return (run & 1)!=0;
            if ((run & 1) != 0 && bits!=null)bits.set(position,end);
            if ((run & 1) != 0 && pixels != null) {
                for (int i = position; i < end; i++) pixels[(i % h)*w + i/h] = color;
            }
            position = end;
        }
        if (probe<0 && position != w*h) throw invalid();
        return false;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("无效的 COCO RLE");
    }
}
