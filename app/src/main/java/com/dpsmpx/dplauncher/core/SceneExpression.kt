// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import kotlin.math.*

/** Immutable bounded expression tree, parsed once; no runtime interpreter loops or external inputs. */
data class SceneExpression private constructor(private val root:Node){
    private enum class Op { CONST, PHASE, X, Y, TIME, NOISE, NEG, ADD, SUB, MUL, DIV, SIN, COS, ABS, MIN, MAX, CLAMP }
    private data class Node(val op:Op,val value:Double=0.0,val a:Node?=null,val b:Node?=null,val c:Node?=null,val depth:Int=1){
        val timed:Boolean = op==Op.TIME || a?.timed==true || b?.timed==true || c?.timed==true
        fun eval(p:Double,u:Double,v:Double,limit:Double):Double{
            val x=a?.eval(p,u,v,limit) ?: 0.0
            val y=b?.eval(p,u,v,limit) ?: 0.0
            val result=when(op){
                Op.CONST->value
                Op.PHASE,Op.TIME->p
                Op.X->u
                Op.Y->v
                Op.NOISE->GradientNoise.sample(x,y,c!!.eval(p,u,v,limit))
                Op.NEG->-x
                Op.ADD->x+y
                Op.SUB->x-y
                Op.MUL->x*y
                Op.DIV->if(abs(y)<1e-9)0.0 else x/y
                Op.SIN->sin(x*2.0*PI)
                Op.COS->cos(x*2.0*PI)
                Op.ABS->abs(x)
                Op.MIN->min(x,y)
                Op.MAX->max(x,y)
                Op.CLAMP->x.coerceIn(-1.0,1.0)
            }
            return if(result.isFinite())result.coerceIn(-limit,limit) else 0.0
        }
    }
    fun evaluate(cycles:Double):Double{
        val phase=if(cycles.isFinite())cycles-floor(cycles) else 0.0
        return root.eval(phase,0.0,0.0,1000.0)
    }
    internal val timed get()=root.timed
    // Keep elapsed time continuous over long wallpaper sessions, independently of wrapped motion phase.
    internal fun sample(x:Double,y:Double,time:Double)=root.eval(time,x,y,1e12)
    fun motion(cycles:Double):Float=evaluate(cycles).coerceIn(-1.0,1.0).toFloat()
    companion object{
        const val MAX_LENGTH=128
        const val MAX_NODES=32
        const val MAX_DEPTH=8
        internal fun field(source:String):SceneExpression{
            require(source.length in 1..MAX_LENGTH)
            return SceneExpression(Parser(source,false,true).parse())
        }
        fun parse(source:String,allowPhase:Boolean):SceneExpression{
            require(source.length in 1..MAX_LENGTH)
            return SceneExpression(Parser(source,allowPhase).parse())
        }
    }
    private class Parser(private val s:String,private val allowPhase:Boolean,private val field:Boolean=false){
        private var pos=0
        private var nodes=0
        private var nesting=0
        private fun peek()=s.getOrNull(pos)
        private fun take(c:Char):Boolean=if(peek()==c){pos++;true}else false
        private fun expect(c:Char){require(take(c))}
        private fun node(op:Op,a:Node?=null,b:Node?=null,c:Node?=null,value:Double=0.0):Node{
            val depth=1+maxOf(a?.depth ?: 0,b?.depth ?: 0,c?.depth ?: 0)
            require(++nodes<=MAX_NODES&&depth<=MAX_DEPTH)
            return Node(op,value,a,b,c,depth)
        }
        fun parse():Node{val n=expression();require(pos==s.length);return n}
        private fun expression():Node{
            var n=term()
            while(true)n=when{
                take('+')->node(Op.ADD,n,term())
                take('-')->node(Op.SUB,n,term())
                else->return n
            }
        }
        private fun term():Node{
            var n=atom()
            while(true)n=when{
                take('*')->node(Op.MUL,n,atom())
                take('/')->node(Op.DIV,n,atom())
                else->return n
            }
        }
        private fun atom():Node{
            require(++nesting<=MAX_DEPTH)
            try{
                if(take('-'))return node(Op.NEG,atom())
                if(take('+'))return atom()
                if(take('(')){val n=expression();expect(')');return n}
                val first=peek() ?: errorInvalid()
                if(first in '0'..'9'||first=='.'){
                    val start=pos
                    while(peek()?.let{it in '0'..'9'||it=='.'}==true)pos++
                    val literal=s.substring(start,pos)
                    require(literal.matches(Regex("[0-9]{0,3}(?:\\.[0-9]{1,6})?|[0-9]{1,3}")))
                    val v=literal.toDoubleOrNull() ?: errorInvalid()
                    require(v.isFinite()&&v in 0.0..999.0)
                    return node(Op.CONST,value=v)
                }
                val start=pos
                while(peek()?.let{it in 'a'..'z'}==true)pos++
                require(pos>start)
                val name=s.substring(start,pos)
                if(name=="p"){require(allowPhase);return node(Op.PHASE)}
                if(field)when(name){
                    "x"->return node(Op.X)
                    "y"->return node(Op.Y)
                    "t"->return node(Op.TIME)
                }
                val op=when(name){
                    "noise"->{require(field);Op.NOISE}
                    "sin"->Op.SIN;"cos"->Op.COS;"abs"->Op.ABS
                    "min"->Op.MIN;"max"->Op.MAX;"clamp"->Op.CLAMP
                    else->errorInvalid()
                }
                expect('(');val a=expression()
                val b=if(op==Op.MIN||op==Op.MAX||op==Op.NOISE){expect(',');expression()}else null
                val c=if(op==Op.NOISE){expect(',');expression()}else null
                expect(')')
                return node(op,a,b,c)
            }finally{nesting--}
        }
        private fun errorInvalid():Nothing=throw IllegalArgumentException("Invalid expression")
    }
}
