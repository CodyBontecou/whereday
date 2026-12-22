package com.bontecou.whereday.export.myself

import java.math.BigDecimal

/**
 * The byte rules for myself.md artifacts (docs/cloud/myself-destination.md): one object, keys sorted, no whitespace,
 * slashes not escaped, non-ASCII as UTF-8, null values left out. Numbers print like iOS's JSONEncoder for the values
 * Whereday has: whole numbers without ".0", others as the shortest plain decimal.
 */
internal object CanonicalJson {
    fun encode(value:Any?):ByteArray = StringBuilder().also {write(it,value)}.toString().toByteArray(Charsets.UTF_8)

    private fun write(out:StringBuilder,value:Any?) {
        when(value) {
            null->out.append("null")
            is String->string(out,value)
            is Boolean->out.append(value)
            is Int,is Long->out.append(value.toString())
            is Double->out.append(number(value))
            is Map<*,*>->{
                out.append('{')
                value.entries.filter {it.value!=null}.sortedBy {it.key as String}.forEachIndexed {i,(k,v)->
                    if(i>0) out.append(',')
                    string(out,k as String);out.append(':');write(out,v)
                }
                out.append('}')
            }
            is List<*>->{
                out.append('[')
                value.forEachIndexed {i,v-> if(i>0) out.append(',');write(out,v)}
                out.append(']')
            }
            else->error("Unsupported JSON value ${value::class.java.simpleName}")
        }
    }

    fun number(value:Double):String {
        require(value.isFinite()) {"JSON numbers must be finite"}
        if(value==Math.rint(value) && Math.abs(value)<1e15) return value.toLong().toString()
        return BigDecimal(value.toString()).stripTrailingZeros().toPlainString()
    }

    private fun string(out:StringBuilder,value:String) {
        out.append('"')
        for(c in value) when {
            c=='"'->out.append("\\\"")
            c=='\\'->out.append("\\\\")
            c=='\n'->out.append("\\n")
            c=='\r'->out.append("\\r")
            c=='\t'->out.append("\\t")
            c=='\b'->out.append("\\b")
            c=='\u000C'->out.append("\\f")
            c<' '->out.append(String.format("\\u%04x",c.code))
            else->out.append(c)
        }
        out.append('"')
    }
}
