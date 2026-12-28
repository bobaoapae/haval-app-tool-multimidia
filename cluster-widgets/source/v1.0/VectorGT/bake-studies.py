"""Bake the three existing wallpaper studies offline, never on the cluster."""
import base64
import sys
from pathlib import Path
from playwright.sync_api import sync_playwright

with sync_playwright() as pw:
    browser = pw.chromium.launch(channel="chrome")
    page = browser.new_page()
    for name in (sys.argv[1:] or ("prisma", "fluxo", "matriz")):
        image = page.evaluate("""name => {
        var canvas = document.createElement("canvas");
        canvas.width = 1920;
        canvas.height = 720;
        var ctx = canvas.getContext("2d");
        ctx.translate(960, 0);
        // Bake at panel scale so the native layer and WebView match exactly.
        ctx.scale(2.74, 1);
        ctx.fillStyle = "#000";
        ctx.fillRect(-960,0,1920,720);
        function pool(x,y,w,h,color) {
            ctx.save();
            ctx.translate(x,y);
            ctx.scale(w,h);
            var shade = ctx.createRadialGradient(0,0,0,0,0,1);
            shade.addColorStop(0,color);
            shade.addColorStop(1,"transparent");
            ctx.fillStyle = shade;
            ctx.fillRect(-1,-1,2,2);
            ctx.restore();
        }
        if (name === "prisma") {
            pool(0,375,410,385,"#122130");
            // Oblique overlapping brushed surfaces, each lit along one cut.
            ctx.save();
            ctx.translate(0,380);
            ctx.rotate(.63);
            [-316,-247,-198,-167,105,178,217,305].forEach(function (x,i) {
                var shade = ctx.createLinearGradient(x,0,x+92,0);
                shade.addColorStop(0,i%3 ? "#273b50" : "#375e7c");
                shade.addColorStop(.04,"#162639");
                shade.addColorStop(1,"#03091600");
                ctx.fillStyle = shade;
                ctx.fillRect(x,-660,92,1320);
                ctx.fillStyle = i%3 ? "#a0cfee47" : "#8cdaffd6";
                ctx.fillRect(x,-660,1.6,1320);
            });
            ctx.restore();
            pool(0,337,256,210,"#010408e6");
        } else if (name === "fluxo") {
            pool(0,545,290,185,"#16466a");
            // Parallel light guides converge at the bottom, like the laminated dials.
            for (var j=0;j<2;j++) {
                ctx.save();
                ctx.scale(j ? -1 : 1,1);
                for (var n=0;n<12;n++) {
                    var x = 141 + n*17;
                    var ink = ctx.createLinearGradient(0,185,0,655);
                    ink.addColorStop(0,"#101d2a00");
                    ink.addColorStop(.58,n%3 ? "#416f9580" : "#74a6c59c");
                    ink.addColorStop(1,"#6094bd16");
                    ctx.strokeStyle = ink;
                    ctx.lineWidth = n%3 ? .55 : 1;
                    ctx.beginPath();
                    ctx.moveTo(x+23,190);
                    ctx.lineTo(x-12,323);
                    ctx.quadraticCurveTo(x-15,336,x-10,353);
                    ctx.lineTo(x+24,490);
                    ctx.quadraticCurveTo(x+31,516,x+57,520+n*7);
                    ctx.lineTo(363,520+n*7);
                    ctx.stroke();
                }
                ctx.restore();
            }
        } else {
            pool(0,525,338,193,"#19496a");
            // Paired triangles form the same angled grid used on the dial track.
            for (var row=0;row<24;row++) {
                for (var col=-18;col<18;col++) {
                    var x = col*22 + row%2*11, y = 177+row*21;
                    var wash = Math.exp(-Math.pow((y-532+Math.abs(x)*.36)/156,2));
                    var k = .5+.5*Math.sin(Math.abs(col+.5)*71+row*137);
                    ctx.globalAlpha = .025 + wash*(.055+.17*k);
                    ctx.fillStyle = k>.83 ? "#a4d0ed" : "#427da7";
                    ctx.strokeStyle = "#8eb3d0";
                    ctx.lineWidth = .33;
                    ctx.beginPath();
                    ctx.moveTo(x,y);
                    ctx.lineTo(x+22,y);
                    ctx.lineTo(x+11,y+(col%2 ? -21 : 21));
                    ctx.closePath();
                    if (k>.36) ctx.fill();
                    ctx.stroke();
                }
            }
            ctx.globalAlpha = 1;
        }
        var sides = ctx.createLinearGradient(-350,0,350,0);
        sides.addColorStop(0,"#000");
        sides.addColorStop(.24,"transparent");
        sides.addColorStop(.76,"transparent");
        sides.addColorStop(1,"#000");
        ctx.fillStyle = sides;
        ctx.fillRect(-960,0,1920,720);
        var fade = ctx.createLinearGradient(0,75,0,720);
        fade.addColorStop(0,"#000");
        fade.addColorStop(.29,"transparent");
        fade.addColorStop(.8,"transparent");
        fade.addColorStop(1,"#000");
        ctx.fillStyle = fade;
        ctx.fillRect(-960,0,1920,720);
        return canvas.toDataURL("image/webp", .94).split(",")[1];
    }""", name)
        Path(__file__).with_name(name + ".webp").write_bytes(base64.b64decode(image))
    browser.close()
