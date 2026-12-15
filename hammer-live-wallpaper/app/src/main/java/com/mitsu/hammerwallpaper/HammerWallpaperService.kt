package com.mitsu.hammerwallpaper

import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.*

class HammerWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = HammerEngine()

    inner class HammerEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private var width = 1
        private var height = 1
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val start = System.currentTimeMillis()
        private val frame = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) handler.postDelayed(this, 40L)
            }
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            handler.removeCallbacks(frame)
            if (visible) handler.post(frame)
        }
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w; height = h
            drawFrame()
        }
        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }
        override fun onDestroy() {
            handler.removeCallbacks(frame)
            super.onDestroy()
        }

        private fun color(c: Int) = c
        private fun fill(c: Int, style: Paint.Style = Paint.Style.FILL) {
            paint.shader = null; paint.color = c; paint.style = style; paint.strokeWidth = 3f
        }
        private fun oval(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, col: Int) {
            fill(col); c.drawOval(x-rx, y-ry, x+rx, y+ry, paint)
        }
        private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, col: Int, sw: Float) {
            fill(col, Paint.Style.STROKE); paint.strokeWidth = sw; paint.strokeCap = Paint.Cap.ROUND
            c.drawLine(x1,y1,x2,y2,paint); paint.style = Paint.Style.FILL
        }
        private fun path(c: Canvas, pts: FloatArray, col: Int, sw: Float = 0f) {
            val p = Path(); p.moveTo(pts[0],pts[1])
            var i=2
            while(i<pts.size){p.lineTo(pts[i],pts[i+1]);i+=2}
            if(sw>0f){fill(col,Paint.Style.STROKE);paint.strokeWidth=sw;paint.strokeJoin=Paint.Join.ROUND}
            else {p.close();fill(col)}
            c.drawPath(p,paint); paint.style=Paint.Style.FILL
        }
        private fun worker(c: Canvas, x: Float, floor: Float, scale: Float, t: Float, repair: Boolean) {
            c.save()
            c.translate(x, floor)
            c.scale(scale, scale)
            val swing = sin(t*7f)*5f
            // ground shadow
            oval(c,0f,5f,36f,7f,0x55000000.toInt())
            // legs and heavy boots
            line(c,-10f,-48f+swing,-15f,-8f,0xff263342.toInt(),13f)
            line(c,10f,-48f-swing,15f,-8f,0xff354252.toInt(),13f)
            oval(c,-19f,-5f,13f,6f,0xff171b20.toInt()); oval(c,17f,-5f,13f,6f,0xff171b20.toInt())
            // trousers highlights
            line(c,-10f,-42f,-12f,-17f,0xff596574.toInt(),2f)
            line(c,10f,-42f,13f,-17f,0xff657180.toInt(),2f)
            // torso work jacket / hi-vis vest
            val body = Path().apply { moveTo(-20f,-112f); lineTo(19f,-112f); lineTo(25f,-52f); lineTo(-24f,-52f); close() }
            paint.shader = LinearGradient(-20f,-110f,24f,-55f, if(repair) intArrayOf(0xff176caa.toInt(),0xff073c69.toInt()) else intArrayOf(0xffffb52e.toInt(),0xffb95a12.toInt()),null,Shader.TileMode.CLAMP)
            c.drawPath(body,paint); paint.shader=null
            // reflective strips
            line(c,-16f,-86f,18f,-86f,0xfff5e7b5.toInt(),4f)
            line(c,-15f,-68f,19f,-68f,0xfff5e7b5.toInt(),4f)
            // arms
            line(c,-18f,-104f,-31f,-73f,0xffc98d67.toInt(),10f)
            line(c,18f,-104f,29f,-80f,0xffc98d67.toInt(),10f)
            // neck and head
            fill(0xffbd805e.toInt()); c.drawRoundRect(-6f,-123f,7f,-108f,4f,4f,paint)
            oval(c,0f,-137f,16f,19f,0xffd69a73.toInt())
            // face details
            oval(c,-6f,-140f,2f,2f,0xff29221f.toInt()); oval(c,6f,-140f,2f,2f,0xff29221f.toInt())
            line(c,-5f,-128f,5f,-128f,0xff704331.toInt(),1.8f)
            // helmet
            fill(0xffe6a51e.toInt()); c.drawRoundRect(-18f,-159f,18f,-147f,8f,8f,paint)
            oval(c,0f,-157f,20f,7f,0xffffc83d.toInt())
            line(c,-18f,-150f,18f,-150f,0xff9a6515.toInt(),2f)
            // tool belt
            line(c,-19f,-57f,20f,-57f,0xff3a2a20.toInt(),5f)
            oval(c,9f,-57f,4f,4f,0xffd5a34c.toInt())
            // hammer in hand; repairer carries a spanner
            if (!repair) {
                val raise = if (t%5f < 2.7f) sin(t*2f)*15f else -35f
                line(c,27f,-80f,42f,-112f+raise,0xff80502c.toInt(),5f)
                line(c,35f,-121f+raise,52f,-115f+raise,0xff59616a.toInt(),9f)
                line(c,35f,-121f+raise,30f,-111f+raise,0xff8a9299.toInt(),5f)
            } else {
                line(c,27f,-80f,39f,-109f,0xff80502c.toInt(),5f)
                line(c,31f,-113f,48f,-113f,0xffb8c2c8.toInt(),5f)
            }
            c.restore()
        }

        private fun drawCracks(c: Canvas, cx: Float, cy: Float, radius: Float, alpha: Int) {
            val rnd = java.util.Random(19)
            for (i in 0 until 15) {
                val a = i * (Math.PI*2/15.0)
                val len = radius * (0.65f + rnd.nextFloat()*0.55f)
                val ex = cx + cos(a).toFloat()*len
                val ey = cy + sin(a).toFloat()*len
                val midx = cx + cos(a+0.12).toFloat()*len*0.52f
                val midy = cy + sin(a+0.12).toFloat()*len*0.52f
                fill(Color.argb(alpha,225,240,250),Paint.Style.STROKE); paint.strokeWidth=2f
                val p=Path();p.moveTo(cx,cy);p.lineTo(midx,midy);p.lineTo(ex,ey);c.drawPath(p,paint)
                if(i%2==0){p.reset();p.moveTo(midx,midy);p.lineTo(midx+cos(a+0.8).toFloat()*24f,midy+sin(a+0.8).toFloat()*24f);c.drawPath(p,paint)}
            }
            fill(Color.argb(alpha/2,255,255,255),Paint.Style.STROKE);paint.strokeWidth=1f
            c.drawCircle(cx,cy,radius*0.14f,paint)
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    val c=canvas
                    val w=c.width.toFloat(); val h=c.height.toFloat()
                    c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    val elapsed=((System.currentTimeMillis()-start)%26000L)/1000f
                    val floor=h*0.82f
                    val cycle=elapsed
                    // A restrained workshop glow/shadow at the bottom, leaving icons legible.
                    val glow=Paint(Paint.ANTI_ALIAS_FLAG).apply { shader=LinearGradient(0f,floor-100f,0f,h,0x00000000.toInt(),0x33232a31.toInt(),Shader.TileMode.CLAMP) }
                    c.drawRect(0f,floor-100f,w,h,glow)
                    val firstX = when {
                        cycle<5f -> -30f+(w*0.48f+30f)*(cycle/5f)
                        cycle<11f -> w*0.48f
                        else -> w*0.48f
                    }
                    val scale=min(w/420f, h/760f).coerceIn(0.72f,1.45f)
                    if(cycle<13f) worker(c,firstX,floor,scale,cycle,false)
                    if(cycle>=13f) {
                        val repairT=cycle-13f
                        val x= if(repairT<4f) w+30f-(w*0.48f+30f)*(repairT/4f) else w*0.48f
                        worker(c,x,floor,scale,repairT,true)
                    }
                    if(cycle>=7f && cycle<19f) {
                        val fade=if(cycle<8f)((cycle-7f)*255).toInt() else if(cycle>17f)((19f-cycle)*127).toInt() else 255
                        drawCracks(c,w*0.52f,h*0.48f,min(w,h)*0.43f,fade.coerceIn(0,255))
                        if(cycle<8f){
                            val flash=Paint().apply{color=Color.argb(((8f-cycle)*35).toInt().coerceIn(0,80),220,240,255)}
                            c.drawRect(0f,0f,w,h,flash)
                        }
                    }
                    // Subtle glass glint during repair, fading out as the pane is restored.
                    if(cycle>=17f && cycle<20f){
                        val a=((20f-cycle)*28).toInt().coerceIn(0,80)
                        fill(Color.argb(a,220,245,255)); c.drawRect(0f,0f,w,h,paint)
                    }
                }
            } catch (_: Exception) {
            } finally {
                if(canvas!=null) holder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
