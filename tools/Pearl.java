import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import static java.lang.Math.*;

// Offline orthographic, depth-tested ceramic shells. JDK 17, no runtime renderer.
class Pearl {
    static int w,h;
    static double[] depth;
    static BufferedImage img;
    static double tilt,spin;
    static int kind;
    record V(double x,double y,double z){
        V sub(V b){return new V(x-b.x,y-b.y,z-b.z);}
        V cross(V b){return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        V unit(){double r=sqrt(x*x+y*y+z*z)+1e-12;return new V(x/r,y/r,z/r);}
    }
    static double p(double x,double e){return copySign(pow(abs(x),e),x);}
    static V point(double a,double b,double x,double y,double z,double rx,double ry,double rz,double e,double f,double roll){
        double u=rx*p(cos(b),e)*p(cos(a),f), v=ry*p(sin(b),e);
        double X=x+u*cos(roll)-v*sin(roll),Y=y+u*sin(roll)+v*cos(roll),Z=z+rz*p(cos(b),e)*p(sin(a),f);
        if(kind==1){
            double t=Y*cos(tilt)-(Z+85)*sin(tilt);
            Z=Y*sin(tilt)+(Z+85)*cos(tilt)-85;
            Y=t;
        }else if(kind==2){
            double t=X*cos(spin)+Z*sin(spin);
            Z=Z*cos(spin)-X*sin(spin);
            X=t;
        }
        return new V(2*(X+w*.5),2*(Y+(kind==2?76:kind==1?220:4)),Z);
    }
    record Vertex(V pos,double light){}
    static void shell(double x,double y,double z,double rx,double ry,double rz,double e,double f,double roll,double low,double high,int material){
        Vertex[] last=null;
        for(int j=0;j<=96;j++){
            Vertex[] row=new Vertex[161];
            for(int i=0;i<=160;i++){
                double a=i*PI/80,b=(low+(high-low)*j/96)*PI/2;
                V q=point(a,b,x,y,z,rx,ry,rz,e,f,roll);
                V da=point(a+.0001,b,x,y,z,rx,ry,rz,e,f,roll).sub(point(a-.0001,b,x,y,z,rx,ry,rz,e,f,roll));
                V db=point(a,b+.0001,x,y,z,rx,ry,rz,e,f,roll).sub(point(a,b-.0001,x,y,z,rx,ry,rz,e,f,roll));
                V n=db.cross(da).unit();
                double l=174+54*n.z-31*n.y-10*n.x+30*pow(max(0,-.55*n.x-.57*n.y+.61*n.z),14)
                    +48*exp(-pow((abs(n.x)-.78)/.11,2))*max(0,n.z)-16*pow(max(0,n.y),4);
                if(kind==0)l-=18*exp(-q.y/36);
                if(material==1)l=16+28*abs(n.y)+18*abs(n.x);
                if(material==2)l=123+70*abs(n.x)+33*n.z;
                if(material==3)l=134+50*n.z+32*n.y;
                row[i]=new Vertex(q,l);
                if(j>0 && i>0){
                    tri(last[i-1],row[i],row[i-1]);
                    tri(last[i-1],last[i],row[i]);
                }
            }
            last=row;
        }
    }
    static void tri(Vertex a,Vertex b,Vertex c){
        V q=a.pos,r=b.pos,s=c.pos;
        V e=r.sub(q),f=s.sub(q);
        double det=e.x*f.y-e.y*f.x;
        if(abs(det)<1e-9)return;
        int xmax=min(img.getWidth()-1,(int)max(q.x,max(r.x,s.x))),ymax=min(img.getHeight()-1,(int)max(q.y,max(r.y,s.y)));
        for(int y=max(0,(int)min(q.y,min(r.y,s.y)));y<=ymax;y++)
        for(int x=max(0,(int)min(q.x,min(r.x,s.x)));x<=xmax;x++){
            double u=((x-q.x)*f.y-(y-q.y)*f.x)/det,v=((y-q.y)*e.x-(x-q.x)*e.y)/det;
            if(u<-.00001||v<-.00001||u+v>1.00001)continue;
            double z=q.z+u*e.z+v*f.z;
            int k=y*img.getWidth()+x;
            if(z<=depth[k])continue;
            depth[k]=z;
            int l=(int)(a.light+u*(b.light-a.light)+v*(c.light-a.light));
            img.setRGB(x,y,0xff000000|min(l,255)<<16|min(l+1,255)<<8|min(l+8,255));
        }
    }
    static BufferedImage render(int type,double t){
        kind=type;
        w=kind==2?176:400;h=kind==2?244:kind==1?236:176;
        img=new BufferedImage(w*2,h*2,2);
        depth=new double[w*h*4];
        java.util.Arrays.fill(depth,-9999);
        if(kind==0){
            shell(0,0,0,190,160,91,.46,.59,0,0,1,0);
            shell(0,0,90,44,6,2,.75,1,0,0,1,2);
        }else if(kind==1){
            tilt=1.89*t;
            shell(0,-2,0,190,90,91,.59,.62,0,-1,0,0);
            shell(0,-2,0,190,4,91,.55,.62,0,0,1,0);
            for(int side:new int[]{-1,1})shell(side*86,1,0,74,8,66,.85,.82,0,0,1,3);
        }else{
            spin=.62*(1-t)-.12;
            shell(-24,71,0,19,80,19,.32,1,-.22,-1,1,0);
            shell(-7,147,0,18,5,18,.38,1,-.22,-1,1,2);
            shell(-18,0,0,61,46,48,1,1,.48,-1,1,0);
            shell(34,22,0,38,38,40,.76,.9,.42,-1,1,0);
            shell(61,34,13,11,21,21,1,1,.42,-1,1,3);
            shell(-27,-13,46,22,7,3,.62,1,.48,-1,1,1);
            shell(-28,56,19,3,7,2,1,1,-.22,-1,1,1);
        }
        var dst=new BufferedImage(w,h,2);
        var g=dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img,0,0,w,h,null);
        g.dispose();
        return dst;
    }
    public static void main(String[] args)throws Exception{
        for(int k=0;k<3;k++){
            int cols=k==0?1:k==1?6:5,rows=k==0?1:k==1?5:3;
            var frame=render(k,0);
            var sheet=new BufferedImage(cols*w,rows*h,2);
            var g=sheet.createGraphics();
            for(int i=0;i<cols*rows;i++)g.drawImage(render(k,(double)i/max(1,cols*rows-1)),(i%cols)*w,(i/cols)*h,null);
            g.dispose();
            ImageIO.write(sheet,"png",new File("app/src/main/res/drawable-nodpi/pearl_"+new String[]{"body","lid","bud"}[k]+".png"));
        }
    }
}
