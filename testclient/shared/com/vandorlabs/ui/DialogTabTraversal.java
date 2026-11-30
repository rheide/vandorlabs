package com.vandorlabs.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Walk a notebook through real clicks. Revisit known pages to reach unexplored tabs. */
public final class DialogTabTraversal {
    private final Map<String,Map<String,String>> pages=new LinkedHashMap<>();
    private String previousPage,previousAction;

    public String next(String page,List<String> enabled){
        if(previousPage!=null)pages.get(previousPage).put(previousAction,page);
        Map<String,String> outgoing=pages.computeIfAbsent(page,k->new LinkedHashMap<>());
        for(String action:enabled)if(!outgoing.containsKey(action))outgoing.put(action,null);
        if(pages.size()>100)throw new IllegalStateException("Unbounded notebook states");
        // Find the first click on a shortest path to any as-yet untried transition.
        Deque<String> queue=new ArrayDeque<>();
        Map<String,String> firstClick=new LinkedHashMap<>();
        queue.add(page);firstClick.put(page,null);
        while(!queue.isEmpty()){
            String current=queue.removeFirst();
            for(Map.Entry<String,String> step:pages.get(current).entrySet()){
                String first=current.equals(page)?step.getKey():firstClick.get(current);
                if(current.equals(page)&&!enabled.contains(first))continue;
                if(step.getValue()==null){
                    previousPage=page;previousAction=first;return first;
                }
                if(!firstClick.containsKey(step.getValue())){
                    firstClick.put(step.getValue(),first);queue.addLast(step.getValue());
                }
            }
        }
        previousPage=null;previousAction=null;return null;
    }
}
