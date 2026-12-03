package net.jucent.createbattlecreatures.client;

final class MeshWinding {
    private MeshWinding() {}

    static void faceOutward(float[][] vertices,float[][] uv) {
        var v=vertices[1];vertices[1]=vertices[3];vertices[3]=v;
        var t=uv[1];uv[1]=uv[3];uv[3]=t;
    }
}
