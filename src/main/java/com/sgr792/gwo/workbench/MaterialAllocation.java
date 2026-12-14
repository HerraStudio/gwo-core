package com.sgr792.gwo.workbench;
import java.util.*;
/** Maximum-flow allocation prevents overlapping item/tag ingredients from consuming each other. */
public final class MaterialAllocation {
 private MaterialAllocation() {}
 public static int[] plan(int[] stock,int[] need,boolean[][] matches) {
  int n=stock.length,m=need.length,s=n+m,t=s+1,N=t+1,total=0;int[][] cap=new int[N][N];
  for(int i=0;i<n;i++){cap[s][i]=stock[i];for(int j=0;j<m;j++)if(matches[i][j])cap[i][n+j]=stock[i];}
  for(int j=0;j<m;j++){cap[n+j][t]=need[j];total+=need[j];}
  int flow=0;while(flow<total){int[] prev=new int[N];Arrays.fill(prev,-1);prev[s]=s;ArrayDeque<Integer> q=new ArrayDeque<>();q.add(s);
   while(!q.isEmpty()&&prev[t]<0){int v=q.remove();for(int w=0;w<N;w++)if(cap[v][w]>0&&prev[w]<0){prev[w]=v;q.add(w);}}
   if(prev[t]<0)return null;int add=Integer.MAX_VALUE;for(int v=t;v!=s;v=prev[v])add=Math.min(add,cap[prev[v]][v]);
   for(int v=t;v!=s;v=prev[v]){cap[prev[v]][v]-=add;cap[v][prev[v]]+=add;}flow+=add;
  }
  int[] used=new int[n];for(int i=0;i<n;i++)used[i]=stock[i]-cap[s][i];return used;
 }
}
