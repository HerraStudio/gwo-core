package com.sgr792.gwo.client.render.fx;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

/** CPU texture uploads must not inherit another renderer's row strides, skips or PBO. */
final class FlashlightPixelUnpackState implements AutoCloseable {
    private final int alignment=GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
    private final int row=GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
    private final int pixels=GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
    private final int rows=GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
    private final int swap=GL11.glGetInteger(GL11.GL_UNPACK_SWAP_BYTES);
    private final int buffer=GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
    FlashlightPixelUnpackState() {
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT,4);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SWAP_BYTES,0);
    }
    public void close() {
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT,alignment);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,row);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,pixels);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,rows);
        GL11.glPixelStorei(GL11.GL_UNPACK_SWAP_BYTES,swap);
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,buffer);
    }
}
