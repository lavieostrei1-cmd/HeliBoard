// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.touch;

import java.util.Arrays;

/** Compact LSTM prior. Fixed 12 characters, no connections or text retention. */
public final class HebrewLongContext {
    public static final int WINDOW=12, LETTERS=27;
    private static final int PAD=28, SPACE=27, EMB=16,H=24,G=4*H,FIRST='א';
    private final float[] state=new float[H],cell=new float[H],gate=new float[G];
    private final int[] tokens=new int[WINDOW];
    private final float[] result=new float[LETTERS];

    private static float sigmoid(float x){return (float)(1/(1+Math.exp(-Math.max(-25,Math.min(25,x)))));}
    static boolean plain(CharSequence value){
        if(value==null||value.length()==0)return false;
        for(int i=0;i<value.length();i++)if(!HebrewTouchDecoder.isHebrew(value.charAt(i)))return false;
        return true;
    }

    private int appendReverse(CharSequence text,int out) {
        if(!plain(text))return out;
        for(int i=text.length()-1;i>=0&&out>=0;i--)tokens[out--]=text.charAt(i)-FIRST;
        return out;
    }

    /** Build from existing ephemeral editor context, not a new context store. */
    public float[] infer(CharSequence prefix,CharSequence previous,CharSequence older,CharSequence oldest) {
        Arrays.fill(tokens,PAD);
        int out=appendReverse(prefix,WINDOW-1);
        if(out>=0&&plain(previous)){
            tokens[out--]=SPACE;out=appendReverse(previous,out);
            if(out>=0&&plain(older)){
                tokens[out--]=SPACE;out=appendReverse(older,out);
                if(out>=0&&plain(oldest)){tokens[out--]=SPACE;appendReverse(oldest,out);}
            }
        }
        return inferTokens(tokens);
    }

    /** Public synthetic-benchmark entry point; values outside vocabulary become PAD. */
    public float[] inferTokens(int[] context) {
        if(context==null||context.length!=WINDOW) throw new IllegalArgumentException("12 character tokens required");
        Arrays.fill(state,0);Arrays.fill(cell,0);
        for(int t=0;t<WINDOW;t++){
            int token=context[t];if(token<0||token>PAD)token=PAD;
            System.arraycopy(HebrewLstmWeights.LSTM_B,0,gate,0,G);
            for(int j=0;j<EMB;j++) {
                float a=HebrewLstmWeights.LSTM_E[token*EMB+j];
                for(int k=0;k<G;k++)gate[k]+=a*HebrewLstmWeights.LSTM_W[j*G+k];
            }
            for(int j=0;j<H;j++){
                float a=state[j];
                for(int k=0;k<G;k++)gate[k]+=a*HebrewLstmWeights.LSTM_W[(EMB+j)*G+k];
            }
            for(int j=0;j<H;j++){
                float i=sigmoid(gate[j]),f=sigmoid(gate[H+j]),o=sigmoid(gate[2*H+j]),g=(float)Math.tanh(gate[3*H+j]);
                cell[j]=f*cell[j]+i*g;state[j]=o*(float)Math.tanh(cell[j]);
            }
        }
        System.arraycopy(HebrewLstmWeights.LSTM_OB,0,result,0,LETTERS);
        for(int j=0;j<H;j++)for(int k=0;k<LETTERS;k++)result[k]+=state[j]*HebrewLstmWeights.LSTM_O[j*LETTERS+k];
        Arrays.fill(state,0);Arrays.fill(cell,0);Arrays.fill(gate,0);
        Arrays.fill(tokens,PAD);
        return result;
    }
    public void clear(){Arrays.fill(state,0);Arrays.fill(cell,0);Arrays.fill(gate,0);Arrays.fill(tokens,PAD);Arrays.fill(result,0);}
}
