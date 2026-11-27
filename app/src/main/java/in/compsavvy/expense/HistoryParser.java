package in.compsavvy.expense;
import java.util.*;import java.util.regex.*;import java.time.*;import java.time.format.*;import java.math.*;
/** Heuristic parser for OCR'd UPI history screenshots. */
class HistoryParser {
 static class Line {String text; int x,y,h; Line(String t,int x,int y,int h){text=t;this.x=x;this.y=y;this.h=h;}}
 static class Row {String vendor="",date="",ref="",kind="expense",status="unknown";long paise;boolean verified=false;String note="";}
 static Pattern heading=Pattern.compile("(?i)^(paid to|payment to|sent to|received from|payment received from|credited from|debited to)\\b\\s*:?(.*)$");
 static Pattern amount=Pattern.compile("(?:\\+\\s*)?(?:₹|INR|Rs\\.?|रु\\.?|रुपये)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
 static List<Row> parse(List<Line> raw,LocalDate capture){
  ArrayList<Line> lines=new ArrayList<>();
  for(Line l:raw){String t=clean(l.text); if(!t.isEmpty()) lines.add(new Line(t,l.x,l.y,l.h));}
  lines.sort(Comparator.comparingInt((Line l)->l.y).thenComparingInt(l->l.x));
  ArrayList<Row> out=new ArrayList<>();
  ArrayList<Integer> heads=new ArrayList<>();
  for(int i=0;i<lines.size();i++) if(isHeading(lines.get(i).text)) heads.add(i);
  for(int n=0;n<heads.size();n++){
   int i=heads.get(n); Line h=lines.get(i); Row r=new Row(); fillFromHeading(r,h.text);
   int end=n+1<heads.size()? lines.get(heads.get(n+1)).y : Integer.MAX_VALUE;
   StringBuilder bucket=new StringBuilder();
   for(int j=i+1;j<lines.size();j++){
    Line l=lines.get(j); if(l.y>=end) break; String t=l.text; bucket.append(t).append('\n');
    if(r.vendor.isEmpty() && l.x<h.x+h.h*5){String candidate=amount.matcher(t).replaceAll("").trim();if(!candidate.isEmpty()&&likelyVendor(candidate)&&candidate.matches(".*[\\p{L}].*"))r.vendor=candidate;}
    if(r.paise==0){Matcher am=amount.matcher(t); if(am.find()) r.paise=toPaise(am.group(1)); else if(l.x>h.x+h.h*5&&t.matches("[+]?\\s*[0-9][0-9,]*(?:\\.[0-9]{1,2})?")) r.paise=toPaise(t.replace("+", "").trim());}
   }
   String all=h.text+"\n"+bucket.toString();
   Matcher inline=amount.matcher(r.vendor);if(inline.find()){if(r.paise==0)r.paise=toPaise(inline.group(1));r.vendor=r.vendor.substring(0,inline.start()).trim();}
   if(r.vendor.isEmpty()) r.vendor=inferVendor(all);
   if(r.paise==0){Matcher am=amount.matcher(all); while(am.find()) r.paise=Math.max(r.paise,toPaise(am.group(1)));}
   r.date=date(all,capture);
   String low=all.toLowerCase(Locale.ROOT);
   if(low.contains("failed")||low.contains("declined")) r.status="failed";
   else if(low.contains("pending")||low.contains("processing")) r.status="pending";
   else if(low.contains("debited from")||low.contains("credited to")||low.contains("successful")||low.contains("success")) r.status="success";
   Matcher ref=Pattern.compile("(?i)(?:UPI transaction ID|UTR|RRN|UPI reference|transaction id)\\s*[:#]?\\s*([A-Za-z0-9]{8,24})").matcher(all);
   if(ref.find()) r.ref=ref.group(1);
   if(!r.vendor.isEmpty() && r.paise>0){ out.add(r); }
  }
  return out;
 }
 static boolean same(Row x,Row y){return x.vendor.equalsIgnoreCase(y.vendor)&&x.date.equals(y.date)&&x.kind.equals(y.kind);}
 static List<Row> reconcile(List<Row> a,List<Row> b){List<Row> result=new ArrayList<>();boolean[] used=new boolean[b.size()];int[] matches=new int[a.size()];Arrays.fill(matches,-1);for(int k=0;k<a.size();k++){Row x=a.get(k);for(int i=0;i<b.size();i++){Row y=b.get(i);if(!used[i]&&same(x,y)&&x.paise==y.paise&&x.status.equals(y.status)){matches[k]=i;used[i]=true;break;}}}for(int k=0;k<a.size();k++){Row x=a.get(k);if(matches[k]<0){for(int i=0;i<b.size();i++)if(!used[i]&&same(x,b.get(i))){matches[k]=i;used[i]=true;break;}}if(matches[k]>=0){Row y=b.get(matches[k]);x.verified=x.paise==y.paise&&x.status.equals("success")&&y.status.equals("success");if(!x.verified){x.note="OCR needs review: first pass ₹"+BigDecimal.valueOf(x.paise,2)+", second pass ₹"+BigDecimal.valueOf(y.paise,2)+". Check the screenshot.";if(x.status.equals("failed")||x.status.equals("pending")){}else if(y.status.equals("failed")||y.status.equals("pending"))x.status=y.status;else x.status="unknown";}}else x.note="Only one OCR pass found this row. Check the screenshot.";result.add(x);}for(int i=0;i<b.size();i++)if(!used[i]){Row y=b.get(i);y.note="Only one OCR pass found this row. Check the screenshot.";result.add(y);}return result;}
 static boolean isHeading(String t){return heading.matcher(t).find();}
 static void fillFromHeading(Row r,String t){Matcher m=heading.matcher(t); if(m.find()){String lead=m.group(1).toLowerCase(Locale.ROOT); r.kind=lead.contains("received")||lead.contains("credited")?"income":"expense"; r.vendor=m.group(2).trim();}}
 static String clean(String s){return s==null?"":s.replace('\u20B9','₹').replaceAll("\\s+"," ").trim();}
 static boolean likelyVendor(String t){String low=t.toLowerCase(Locale.ROOT); return !low.matches(".*(debited|credited|failed|pending|today|yesterday|days? ago|home|search|alerts|history|₹|[0-9]{1,2} [a-z]{3,9}).*");}
 static String inferVendor(String block){for(String line:block.split("\\n")){if(likelyVendor(line) && !isHeading(line)) return line.trim();} return "";}
 static long toPaise(String n){try{return new BigDecimal(n.replace(",","")).movePointRight(2).longValue();}catch(Exception e){return 0;}}
 static String date(String t,LocalDate now){Matcher m=Pattern.compile("(?i)\\b(\\d{1,2})\\s+([A-Za-z]{3,9})(?:\\s+(20\\d{2}))?\\b").matcher(t);while(m.find()){try{String mon=m.group(2).substring(0,3);Month month=Month.from(DateTimeFormatter.ofPattern("MMM",Locale.ENGLISH).parse(mon.substring(0,1).toUpperCase(Locale.ROOT)+mon.substring(1).toLowerCase(Locale.ROOT)));LocalDate d=LocalDate.of(m.group(3)==null?now.getYear():Integer.parseInt(m.group(3)),month,Integer.parseInt(m.group(1)));if(m.group(3)==null&&d.isAfter(now)) d=d.minusYears(1);return d.toString();}catch(Exception ignored){}}
  m=Pattern.compile("(?i)\\b(\\d+)\\s+days? ago\\b").matcher(t); if(m.find()) return now.minusDays(Long.parseLong(m.group(1))).toString();
  if(t.toLowerCase(Locale.ROOT).contains("yesterday")) return now.minusDays(1).toString();
  if(t.toLowerCase(Locale.ROOT).contains("today")) return now.toString();
  return "";
 }
}
