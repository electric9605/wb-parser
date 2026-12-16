import org.graalvm.visualvm.lib.jfluid.heap.*;
import java.util.*;
import java.io.*;
class HeapReport {
 public static void main(String[] args) throws Exception {
 Heap heap=HeapFactory.createHeap(new File(args[0]));
 List<JavaClass> list=new ArrayList<>(heap.getAllClasses());
 list.sort(Comparator.comparingLong(JavaClass::getAllInstancesSize).reversed());
 System.out.println("class,count,shallow_bytes");
 for(var c:list) if(list.indexOf(c)<40 || c.getName().startsWith("com.example.parser.model.")) System.out.println(c.getName()+","+c.getInstancesCount()+","+c.getAllInstancesSize());
 }
}
