package app.fitline.train;

import java.time.LocalDate;
import java.util.*;

final class Training {
    static final class Set {
        final String id, day, split, exercise;
        final double kg, rpe;
        final int reps;
        Set(String id, String day, String split, String exercise, double kg, int reps, double rpe) {
            this.id=id; this.day=LocalDate.parse(day).toString(); this.split=split; this.exercise=exercise.trim();
            if (this.exercise.isEmpty() || this.exercise.length()>60 || !Double.isFinite(kg) || kg<0 || kg>9999 || reps<1 || reps>999 || !Double.isFinite(rpe) || (rpe!=0 && (rpe<1 || rpe>10))) throw new IllegalArgumentException();
            this.kg=kg; this.reps=reps; this.rpe=rpe;
        }
    }
    static final class Stats {
        final double volume, meanRpe;
        final int days, sets, reps, rated;
        final double[] daily;
        final int[] dailySets;
        Stats(double volume,double meanRpe,int days,int sets,int reps,int rated,double[] daily,int[] dailySets) {
            this.volume=volume;this.meanRpe=meanRpe;this.days=days;this.sets=sets;this.reps=reps;this.rated=rated;this.daily=daily;this.dailySets=dailySets;
        }
    }
    static Stats between(List<Set> sets,LocalDate end,int length) {
        LocalDate start=end.minusDays(length-1L);
        double[] vol=new double[length];
        int[] count=new int[length];
        int reps=0,n=0,rated=0,days=0;
        double total=0,rpe=0;
        for(Set s:sets) {
            LocalDate date=LocalDate.parse(s.day);
            if(date.isBefore(start)||date.isAfter(end))continue;
            int i=(int)(date.toEpochDay()-start.toEpochDay());
            if(count[i]++==0)days++;
            double work=s.kg*s.reps;
            vol[i]+=work;total+=work;reps+=s.reps;n++;
            if(s.rpe>0){rpe+=s.rpe;rated++;}
        }
        return new Stats(total,rated==0?0:rpe/rated,days,n,reps,rated,vol,count);
    }
    static int secondsLeft(long deadline,long now) {return (int)Math.max(0,(deadline-now+999)/1000);}
}
