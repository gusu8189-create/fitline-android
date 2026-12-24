package app.fitline.train;
import java.time.LocalDate;
import java.util.*;
public final class TrainingTest {
    static int n;
    static void check(boolean b,String name){if(!b)throw new AssertionError(name);n++;}
    static void rejected(Runnable r,String name){try{r.run();throw new AssertionError(name);}catch(IllegalArgumentException ok){n++;}}
    static Training.Set set(String day,double kg,int reps,double rpe){return new Training.Set("id",day,"推"," 器械推胸 ",kg,reps,rpe);}
    public static void main(String[] a){
        List<Training.Set> sample=Arrays.asList(
          set("2026-11-26",3,9,9),set("2026-11-27",90,8,8),set("2026-12-03",80,6,0),
          set("2026-12-03",0,12,6),set("2026-12-04",9,9,9));
        LocalDate end=LocalDate.of(2026,12,3);
        Training.Stats seven=Training.between(sample,end,7);
        check(seven.days==2,"unique active dates");
        check(seven.sets==3,"sets include bodyweight, exclude outside interval");
        check(seven.reps==26,"actual repetition counts");
        check(seven.volume==1200,"kg × reps, group totals");
        check(seven.meanRpe==7&&seven.rated==2,"only rated sets");
        check(seven.daily[0]==720&&seven.daily[6]==480,"both interval endpoints");
        check(seven.dailySets[0]==1&&seven.dailySets[6]==2&&seven.dailySets[1]==0,"per-day count and gaps");
        check(Training.between(sample,end,28).sets==4,"28-day view");
        check(Training.between(sample,end,90).daily.length==90,"90-day chart range");
        check(Training.between(sample,end,1).reps==18,"single day only");
        check(Training.between(Collections.emptyList(),end,7).rated==0,"empty reporting");
        check(set("2026-12-03",1.25,1,10).exercise.equals("器械推胸"),"trimmed exercise");
        rejected(()->set("2026-12-03",-1,3,0),"negative weight");
        rejected(()->set("2026-12-03",1,0,0),"zero reps");
        rejected(()->set("2026-12-03",1,5,10.5),"invalid RPE");
        rejected(()->set("2026-12-03",Double.NaN,5,0),"NaN weight");
        check(Training.secondsLeft(2000,1999)==1,"last fractional second");
        check(Training.secondsLeft(2000,2100)==0,"expired");
        check(Training.secondsLeft(56500,1500)==55,"deadline math");
        System.out.println(n+" training logic assertions passed");
    }
}
