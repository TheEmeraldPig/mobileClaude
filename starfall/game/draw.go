package game

import (
	"image"
	"image/color"
	"math"
	"math/rand"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/vector"
)

var whiteImg = func() *ebiten.Image {
	i := ebiten.NewImage(3, 3)
	i.Fill(color.White)
	return i.SubImage(image.Rect(1, 1, 2, 2)).(*ebiten.Image)
}()

var (
	blendAdd = ebiten.BlendLighter
	blendCut = ebiten.BlendDestinationOut
)

// hq is on while sprites are made once: shapes are anti-aliased then. Shapes drawn every frame
// use batched images instead, which is much faster on phones.
var hq bool

// pixelArt is on while the world is drawn into the low-resolution art buffer: images are then
// scaled with nearest filtering so everything stays crisp pixel art.
var pixelArt bool

const artPx = 16 // art pixels per world unit

func flt() ebiten.Filter {
	if pixelArt {
		return ebiten.FilterNearest
	}
	return ebiten.FilterLinear
}

func fillPath(dst *ebiten.Image, p *vector.Path, c color.Color, b ebiten.Blend) {
	vs, is := p.AppendVerticesAndIndicesForFilling(nil, nil)
	r, g, bl, a := c.RGBA()
	for i := range vs {
		vs[i].SrcX, vs[i].SrcY = 1.5, 1.5
		vs[i].ColorR, vs[i].ColorG, vs[i].ColorB, vs[i].ColorA = float32(r)/0xffff, float32(g)/0xffff, float32(bl)/0xffff, float32(a)/0xffff
	}
	op := &ebiten.DrawTrianglesOptions{FillRule: ebiten.FillRuleFillAll, Blend: b}
	if hq {
		op.FillRule, op.AntiAlias = ebiten.FillRuleNonZero, true
	}
	dst.DrawTriangles(vs, is, whiteImg, op)
}

// poly fills a polygon; outside sprite making it must be convex or a fan from its first point.
func poly(dst *ebiten.Image, c color.Color, pts ...float64) {
	var p vector.Path
	p.MoveTo(float32(pts[0]), float32(pts[1]))
	for i := 2; i < len(pts); i += 2 {
		p.LineTo(float32(pts[i]), float32(pts[i+1]))
	}
	p.Close()
	fillPath(dst, &p, c, ebiten.BlendSourceOver)
}

var discImg = func() *ebiten.Image {
	hq = true
	defer func() { hq = false }()
	img := ebiten.NewImage(130, 130)
	vector.DrawFilledCircle(img, 65, 65, 64, color.White, true)
	return img
}()

func img(dst, src *ebiten.Image, x, y, w, h float64, c color.Color) {
	b := src.Bounds()
	op := &ebiten.DrawImageOptions{Filter: flt()}
	op.GeoM.Scale(w/float64(b.Dx()), h/float64(b.Dy()))
	op.GeoM.Translate(x, y)
	op.ColorScale.ScaleWithColor(c)
	dst.DrawImage(src, op)
}

func circ(dst *ebiten.Image, x, y, r float64, c color.Color) {
	ellipse(dst, x, y, r, r, c)
}

func ellipse(dst *ebiten.Image, x, y, rx, ry float64, c color.Color) {
	if hq {
		vector.DrawFilledCircle(dst, float32(x), float32(y), float32(rx), c, true)
		return
	}
	img(dst, discImg, x-rx*130/128, y-ry*130/128, rx*130/64, ry*130/64, c)
}

func rrect(dst *ebiten.Image, x, y, w, h, r float64, c color.Color) {
	r = math.Max(0, math.Min(r, math.Min(w, h)/2))
	if hq || r < 1 {
		vector.DrawFilledRect(dst, float32(x), float32(y), float32(w), float32(h), c, hq)
		return
	}
	// three rectangles and four quarter discs, none overlapping, so see-through colours stay even
	img(dst, whiteImg, x+r, y, w-2*r, h, c)
	img(dst, whiteImg, x, y+r, r, h-2*r, c)
	img(dst, whiteImg, x+w-r, y+r, r, h-2*r, c)
	for _, q := range [4][2]int{{0, 0}, {1, 0}, {0, 1}, {1, 1}} {
		sub := discImg.SubImage(image.Rect(1+q[0]*64, 1+q[1]*64, 65+q[0]*64, 65+q[1]*64)).(*ebiten.Image)
		img(dst, sub, x+float64(q[0])*(w-r), y+float64(q[1])*(h-r), r, r, c)
	}
}

func line(dst *ebiten.Image, x0, y0, x1, y1, w float64, c color.Color) {
	if hq {
		vector.StrokeLine(dst, float32(x0), float32(y0), float32(x1), float32(y1), float32(w), c, true)
		return
	}
	d := math.Hypot(x1-x0, y1-y0) + 1e-9
	nx, ny := -(y1-y0)/d*w/2, (x1-x0)/d*w/2
	poly(dst, c, x0+nx, y0+ny, x1+nx, y1+ny, x1-nx, y1-ny, x0-nx, y0-ny)
	circ(dst, x0, y0, w/2, c)
	circ(dst, x1, y1, w/2, c)
}

func shade(c color.RGBA, k float64) color.RGBA {
	f := func(v uint8) uint8 {
		if k > 1 {
			return uint8(math.Min(255, float64(v)+(255-float64(v))*(k-1)))
		}
		return uint8(float64(v) * k)
	}
	return color.RGBA{f(c.R), f(c.G), f(c.B), c.A}
}

func alpha(c color.RGBA, a float64) color.RGBA {
	return color.RGBA{uint8(float64(c.R) * a), uint8(float64(c.G) * a), uint8(float64(c.B) * a), uint8(float64(c.A) * a)}
}

// Biome look
type Biome struct {
	SkyTop, SkyLow color.RGBA
	Hills          [3]color.RGBA
	Light          [3]float32
	Grass, Soil    color.RGBA
	Stone, Wall    color.RGBA
}

var biomes = []Biome{
	{rgb(0x3d7fe0), rgb(0xcdeeff), [3]color.RGBA{rgb(0x9cc4e4), rgb(0x6aae84), rgb(0x3d7f4c)}, [3]float32{1, 1, 1},
		rgb(0x5ccb4a), rgb(0x8a5a3a), rgb(0x7f8796), rgb(0x3e2c24)},
	{rgb(0x1c1640), rgb(0xc06a9a), [3]color.RGBA{rgb(0x6a4f96), rgb(0x45377a), rgb(0x2b2254)}, [3]float32{.85, .8, 1},
		rgb(0x9a62e6), rgb(0x4e3c60), rgb(0x5f5a7c), rgb(0x241c34)},
	{rgb(0x47285e), rgb(0xffb35a), [3]color.RGBA{rgb(0xd08a68), rgb(0xa45c42), rgb(0x6c3a2c)}, [3]float32{1, .88, .78},
		rgb(0xf0cc84), rgb(0xe0b670), rgb(0xb07e5c), rgb(0x4a2a22)},
}

func nodeCol(nd *Node) color.RGBA {
	switch nd.K {
	case nTree:
		return rgb(0x8a6040)
	case nOre:
		return items[nd.Ore].Col
	}
	return rgb(0x9098a8)
}

// buildSprites makes the level's art once: a soil texture and the background hill layers.
func (g *Game) buildSprites() {
	hq = true
	defer func() { hq = false }()
	// pixel-art soil: clumps in four flat shades, tiling every 64 art pixels
	const n = 64
	px := make([]byte, n*n*4)
	for y := 0; y < n; y++ {
		for x := 0; x < n; x++ {
			// smooth noise that wraps around the texture, cut into flat shades
			sm := func(sc int) float64 {
				fx, fy := float64(x%sc)/float64(sc), float64(y%sc)/float64(sc)
				fx, fy = fx*fx*(3-2*fx), fy*fy*(3-2*fy)
				m := n / sc
				h := func(i, j int) float64 { return hash((x/sc+i)%m, (y/sc+j)%m, sc) }
				top := h(0, 0) + (h(1, 0)-h(0, 0))*fx
				return top + (h(0, 1)+(h(1, 1)-h(0, 1))*fx-top)*fy
			}
			v := sm(16)*.55 + sm(8)*.3 + sm(4)*.15 + (hash(x, y, 1)-.5)*.12
			k := []byte{196, 214, 232, 248}[max(0, min(3, int((v-.25)*8)))]
			copy(px[(y*n+x)*4:], []byte{k, k, k, 255})
		}
	}
	g.soil = ebiten.NewImage(n, n)
	g.soil.WritePixels(px)
	// background hill layers, seamless sideways
	b := biomes[g.lv.biome]
	for i := range g.hills {
		w, h := 1024, 420
		img := ebiten.NewImage(w, h)
		r := rand.New(rand.NewSource(int64(g.lv.biome*10 + i)))
		ph := [4]float64{r.Float64() * 6, r.Float64() * 6, r.Float64() * 6, r.Float64() * 6}
		ridge := func(x float64) float64 {
			u := x / float64(w) * 2 * math.Pi
			amp := []float64{70, 45, 30}[i]
			if g.lv.biome == 2 && i == 0 { // flat-topped mesas
				return 150 + math.Max(-40, math.Min(40, math.Sin(u*3+ph[0])*120))
			}
			return 170 + amp*math.Sin(u*2+ph[0]) + amp*.5*math.Sin(u*5+ph[1]) + amp*.25*math.Sin(u*11+ph[2])
		}
		c := b.Hills[i]
		pts := []float64{0, float64(h)}
		for x := 0.0; x <= float64(w); x += 8 {
			pts = append(pts, x, ridge(x))
		}
		pts = append(pts, float64(w), float64(h))
		poly(img, c, pts...)
		for n := 0; n < 14+i*6; n++ { // silhouettes along the ridge
			x := r.Float64() * float64(w)
			for _, xx := range []float64{x, x - float64(w), x + float64(w)} {
				y, s := ridge(x)+6, 14+r.Float64()*14+float64(i)*8
				switch g.lv.biome {
				case 0:
					line(img, xx, y, xx, y-s*1.4, s*.18, shade(c, .8))
					circ(img, xx, y-s*1.5, s*.7, c)
					circ(img, xx-s*.4, y-s*1.2, s*.5, c)
					circ(img, xx+s*.4, y-s*1.2, s*.5, c)
				case 1:
					line(img, xx, y, xx, y-s*1.6, s*.22, shade(c, 1.1))
					ellipse(img, xx, y-s*1.6, s*.9, s*.45, shade(c, 1.15))
					circ(img, xx-s*.3, y-s*1.7, s*.08, alpha(rgb(0x90ffe0), .6))
				case 2:
					if i > 0 {
						rrect(img, xx-s*.14, y-s*1.5, s*.28, s*1.5, s*.14, c)
						rrect(img, xx-s*.55, y-s*1.1, s*.2, s*.6, s*.1, c)
						rrect(img, xx-s*.55, y-s*.6, s*.55, s*.2, s*.1, c)
					}
				}
			}
		}
		g.hills[i] = img
	}
	g.sky = ebiten.NewImage(1, 64)
	for y := 0; y < 64; y++ {
		k := float64(y) / 63
		mix := func(a, b uint8) uint8 { return uint8(float64(a)*(1-k) + float64(b)*k) }
		g.sky.Set(0, y, color.RGBA{mix(b.SkyTop.R, b.SkyLow.R), mix(b.SkyTop.G, b.SkyLow.G), mix(b.SkyTop.B, b.SkyLow.B), 255})
	}
}

var glowImg = func() *ebiten.Image {
	const n = 64
	px := make([]byte, n*n*4)
	for y := 0; y < n; y++ {
		for x := 0; x < n; x++ {
			d := math.Hypot(float64(x)-31.5, float64(y)-31.5) / 32
			v := byte(255 * math.Pow(math.Max(0, 1-d), 2))
			copy(px[(y*n+x)*4:], []byte{v, v, v, v})
		}
	}
	img := ebiten.NewImage(n, n)
	img.WritePixels(px)
	return img
}()

func glow(dst *ebiten.Image, x, y, r float64, c color.RGBA, a float64) {
	op := &ebiten.DrawImageOptions{Blend: blendAdd, Filter: flt()}
	op.GeoM.Translate(-32, -32)
	op.GeoM.Scale(r/32, r/32)
	op.GeoM.Translate(x, y)
	op.ColorScale.ScaleWithColor(c)
	op.ColorScale.ScaleAlpha(float32(a))
	dst.DrawImage(glowImg, op)
}

// World to screen
func (g *Game) sx(x float64) float64 { return (x - g.camX) * g.ts }
func (g *Game) sy(y float64) float64 { return (y - g.camY) * g.ts }

func (g *Game) drawWorld(dst *ebiten.Image) {
	l, ts := g.lv, g.ts
	W, H := float64(g.W), float64(g.H)
	b := biomes[l.biome]
	op := &ebiten.DrawImageOptions{Filter: flt()}
	op.GeoM.Scale(W, H/64)
	dst.DrawImage(g.sky, op)
	// sun or moon, stars, clouds
	if l.biome == 1 {
		r := rand.New(rand.NewSource(3))
		for i := 0; i < 90; i++ {
			circ(dst, r.Float64()*W, r.Float64()*H*.6, 1+r.Float64()*1.5, alpha(rgb(0xffffff), .3+.5*math.Abs(math.Sin(g.time+float64(i)))))
		}
	}
	sunX, sunY, sunR := W*.75, H*.18, H*.07
	sunC := []color.RGBA{rgb(0xfff4c0), rgb(0xe8e0ff), rgb(0xffd080)}[l.biome]
	if l.biome == 2 {
		sunY, sunR = H*.42, H*.13
	}
	glow(dst, sunX, sunY, sunR*6, sunC, .5)
	circ(dst, sunX, sunY, sunR, sunC)
	for i := 0; i < 7; i++ {
		f := .04 + float64(i%3)*.02
		cx := math.Mod(float64(i)*W*.37+g.time*8*(1+float64(i%3))-g.camX*ts*f, W+H) - H*.4
		cy := H*(.08+.07*float64(i%4)) - (g.camY-10)*ts*.03
		s := H * (.05 + .02*float64(i%3))
		ca := alpha(alpha(rgb(0xffffff), 255.0/255), []float64{.85, .25, .4}[l.biome])
		for k := -2; k <= 2; k++ {
			circ(dst, cx+float64(k)*s*.8, cy+math.Abs(float64(k))*s*.15, s*(1-math.Abs(float64(k))*.2), ca)
		}
	}
	// parallax hills: farther layers move less
	vh := H / ts
	for i, img := range g.hills {
		f := []float64{.1, .22, .4}[i]
		sc := H * .62 / 420
		base := H*.3 + (24-g.camY-vh/2)*ts*f + float64(i)*H*.08
		iw := math.Ceil(1024 * sc)
		ox := -math.Mod(g.camX*ts*f, iw)
		for x := ox - iw; x < W; x += iw {
			op := &ebiten.DrawImageOptions{Filter: flt()}
			op.GeoM.Scale(iw/1024, sc)
			op.GeoM.Translate(math.Floor(x), base)
			dst.DrawImage(img, op)
		}
		if bot := base + 420*sc; bot < H {
			vector.DrawFilledRect(dst, 0, float32(bot-1), float32(W), float32(H-bot+1), b.Hills[i], false)
		}
	}
	for i := range l.nodes {
		if nd := &l.nodes[i]; nd.K == nTree && math.Abs(g.sx(nd.X)-W/2) < W/2+ts*6 {
			g.drawTree(dst, nd)
		}
	}
	g.drawGround(dst)
	for _, le := range l.ledges {
		x0, x1, y := g.sx(le.X0), g.sx(le.X1), g.sy(le.Y)
		if x1 < 0 || x0 > W {
			continue
		}
		pts := []float64{x0, y}
		for t := 0.0; t <= 1.001; t += .125 {
			d := math.Pow(math.Sin(math.Pi*t), .6) * ts * (1.6 + .3*math.Sin(le.X0+t*9))
			pts = append(pts, x0+(x1-x0)*t, y+d)
		}
		poly(dst, shade(b.Stone, .8), pts...)
		rrect(dst, x0-ts*.1, y-ts*.12, x1-x0+ts*.2, ts*.45, ts*.22, b.Grass)
		rrect(dst, x0, y-ts*.12, x1-x0, ts*.1, ts*.05, shade(b.Grass, 1.25))
	}
	for i := range l.nodes {
		if nd := &l.nodes[i]; nd.K != nTree && math.Abs(g.sx(nd.X)-W/2) < W/2+ts*2 {
			g.drawNode(dst, nd)
		}
	}
	// exit portal
	px, py := g.sx(l.exitX), g.sy(l.exitY-1.6)
	rrect(dst, px-ts*1.1, py+ts*1.3, ts*2.2, ts*.35, ts*.15, rgb(0x9098b0))
	if l.portal {
		for i := 0; i < 3; i++ {
			a := g.time*2 + float64(i)*2.1
			ellipse(dst, px, py, ts*(1-.2*float64(i))*(1+.05*math.Sin(a)), ts*(1.3-.2*float64(i)), alpha([]color.RGBA{rgb(0x8060ff), rgb(0x60c0ff), rgb(0xe0f8ff)}[i], .8))
		}
	}
	for _, d := range g.drops {
		cx, cy := center(&d.Body)
		g.drawIcon(dst, d.ID, g.sx(cx), g.sy(cy)+math.Sin(g.time*4+cx)*ts*.08, ts*.55, 0)
	}
	for i := range g.ents {
		g.drawEnt(dst, &g.ents[i])
	}
	g.drawPlayer(dst)
	for _, s := range g.shots {
		circ(dst, g.sx(s.X), g.sy(s.Y), s.R*ts, s.Col)
		circ(dst, g.sx(s.X), g.sy(s.Y), s.R*ts*.5, color.White)
	}
	for _, p := range g.parts {
		if p.Text == "" {
			circ(dst, g.sx(p.X), g.sy(p.Y), p.Size*ts*(1-p.Life/p.Max), alpha(p.Col, 1-p.Life/p.Max))
		}
	}
	for _, nd := range l.nodes {
		if nd.K == nOre && (nd.Ore == itCrystal || nd.Ore == itEmber) {
			glow(dst, g.sx(nd.X), g.sy(nd.Y-.5), ts*2.2, items[nd.Ore].Col, .35)
		}
	}
	if l.portal {
		glow(dst, px, py, ts*4, rgb(0x70a0ff), .6+.2*math.Sin(g.time*3))
	}
	for _, s := range g.shots {
		glow(dst, g.sx(s.X), g.sy(s.Y), ts*1.5, s.Col, .7)
	}
	for _, e := range g.ents {
		if k := kinds[e.K]; k.AI == aiShoot || k.AI >= aiQueen || e.K == 6 {
			cx, cy := center(&e.Body)
			glow(dst, g.sx(cx), g.sy(cy), ts*e.W*1.6, k.Col, .35)
		}
	}
	if l.biome == 1 { // fireflies
		for i := 0; i < 24; i++ {
			fx := math.Mod(float64(i)*37.3+math.Sin(g.time*.3+float64(i))*4, W/ts) + g.camX
			fy := g.camY + math.Mod(float64(i)*13.7, H/ts) + math.Cos(g.time*.5+float64(i))*2
			glow(dst, g.sx(fx), g.sy(fy), ts*.6, rgb(0x90ffb0), .5+.4*math.Sin(g.time*2+float64(i)))
		}
	}
}

func (g *Game) drawNode(dst *ebiten.Image, nd *Node) {
	ts := g.ts
	x, y := g.sx(nd.X), g.sy(nd.Y)
	if nd.K == nChest {
		rrect(dst, x-ts*.45, y-ts*.75, ts*.9, ts*.75, ts*.12, rgb(0x9a6030))
		rrect(dst, x-ts*.45, y-ts*.75, ts*.9, ts*.28, ts*.12, rgb(0xc08040))
		rrect(dst, x-ts*.08, y-ts*.55, ts*.16, ts*.2, ts*.04, rgb(0xffd060))
		return
	}
	st := biomes[g.lv.biome].Stone
	ellipse(dst, x, y-ts*.35, ts*.95, ts*.6, shade(st, .75))
	ellipse(dst, x-ts*.35, y-ts*.55, ts*.55, ts*.45, st)
	ellipse(dst, x+ts*.3, y-ts*.45, ts*.5, ts*.4, shade(st, .9))
	ellipse(dst, x-ts*.45, y-ts*.75, ts*.2, ts*.12, shade(st, 1.3))
	if nd.K == nOre {
		c := items[nd.Ore].Col
		for i := 0; i < 4; i++ {
			gx, gy, s := x+(hash(i, int(nd.X), 3)-.5)*ts*1.1, y-ts*(.3+hash(i, int(nd.X), 4)*.5), ts*(.14+hash(i, 1, int(nd.X))*.08)
			poly(dst, shade(c, .75), gx-s, gy, gx, gy-s*1.3, gx+s, gy, gx, gy+s)
			poly(dst, c, gx-s*.6, gy, gx, gy-s, gx+s*.4, gy-s*.1)
		}
	}
	if nd.HP < nd.Max { // damage bar
		rrect(dst, x-ts*.5, y-ts*1.4, ts, ts*.1, ts*.05, color.RGBA{0, 0, 0, 120})
		rrect(dst, x-ts*.5, y-ts*1.4, ts*nd.HP/nd.Max, ts*.1, ts*.05, rgb(0xffd870))
	}
}

// drawGround draws the land as one textured strip that darkens with depth, then a soft-edged
// band of grass along the surface that turns to bare rock where the slope is steep.
func (g *Game) drawGround(dst *ebiten.Image) {
	l, ts := g.lv, g.ts
	b := biomes[l.biome]
	i0 := max(0, int(g.camX*res)-2)
	i1 := min(len(l.hs)-1, int((g.camX+float64(g.W)/ts)*res)+3)
	bot := g.camY + float64(g.H)/ts + 1
	var vs []ebiten.Vertex
	var is []uint16
	vert := func(x, y float64, c color.RGBA, k float64) {
		vs = append(vs, ebiten.Vertex{DstX: float32(g.sx(x)), DstY: float32(g.sy(y)), SrcX: float32(x * artPx), SrcY: float32(y * artPx),
			ColorR: float32(c.R) / 255 * float32(k), ColorG: float32(c.G) / 255 * float32(k), ColorB: float32(c.B) / 255 * float32(k), ColorA: 1})
	}
	strip := func(rows int) {
		for i := 0; i < i1-i0; i++ {
			for r := 0; r < rows-1; r++ {
				a := uint16(i*rows + r)
				is = append(is, a, a+uint16(rows), a+1, a+1, a+uint16(rows), a+uint16(rows)+1)
			}
		}
	}
	steep := func(i int) bool { return math.Abs(l.hs[min(len(l.hs)-1, i+1)]-l.hs[max(0, i-1)])*res/2 > 1.1 }
	for i := i0; i <= i1; i++ {
		x, h := float64(i)/res, l.hs[i]
		vert(x, h, b.Soil, 1)
		vert(x, math.Max(bot, h+1), b.Soil, 1)
	}
	strip(2)
	dst.DrawTriangles(vs, is, g.soil, &ebiten.DrawTrianglesOptions{Address: ebiten.AddressRepeat})
	// grass (or bare rock on steep slopes): a bright lip, the band, and a dark underside
	vs, is = vs[:0], is[:0]
	for i := i0; i <= i1; i++ {
		x, h := float64(i)/res, l.hs[i]
		c, d := b.Grass, .45
		if steep(i) {
			c, d = b.Stone, .25
		}
		hi, dk := shade(c, 1.25), shade(c, .72)
		for _, row := range []struct {
			y float64
			c color.RGBA
		}{{0, hi}, {2, hi}, {2, c}, {d * artPx, c}, {d * artPx, dk}, {d*artPx + 2, dk}} {
			vert(x, h+row.y/artPx, row.c, 1)
		}
	}
	strip(6)
	dst.DrawTriangles(vs, is, g.soil, &ebiten.DrawTrianglesOptions{Address: ebiten.AddressRepeat})
	if l.biome != 2 { // grass blades
		gc := shade(b.Grass, 1.1)
		for x := math.Floor(g.camX*2) / 2; x < g.camX+float64(g.W)/ts; x += .5 {
			if steep(int(x*res) + 1) {
				continue
			}
			bx, by := g.sx(x), g.sy(l.ground(x))+ts*.05
			hgt := ts * (.2 + hash(int(x*2), 0, 2)*.3)
			sw := math.Sin(g.time*2+x*1.3) * ts * .08
			poly(dst, gc, bx-ts*.05, by, bx+sw, by-hgt, bx+ts*.05, by)
		}
	}
}

func (g *Game) drawTree(dst *ebiten.Image, nd *Node) {
	ts := g.ts
	x, y := g.sx(nd.X), g.sy(nd.Y)
	h := (5 + hash(int(nd.X*10), 0, 1)*3) * ts
	sway := math.Sin(g.time*1.2+nd.X) * ts * .15
	switch g.lv.biome {
	case 0:
		poly(dst, rgb(0x6a4630), x-ts*.35, y+ts*.2, x-ts*.18, y-h, x+ts*.18, y-h, x+ts*.35, y+ts*.2)
		for i, c := range []color.RGBA{rgb(0x2f7a3c), rgb(0x3f9a46), rgb(0x5cc050)} {
			k := 1 - float64(i)*.22
			cx, cy := x+sway-float64(i)*ts*.15, y-h-float64(i)*ts*.3
			circ(dst, cx, cy, ts*1.6*k, c)
			circ(dst, cx-ts*1.2*k, cy+ts*.5, ts*1.1*k, c)
			circ(dst, cx+ts*1.2*k, cy+ts*.4, ts*1.2*k, c)
		}
	case 1:
		poly(dst, rgb(0xd8c8e8), x-ts*.4, y+ts*.2, x-ts*.25+sway, y-h, x+ts*.25+sway, y-h, x+ts*.4, y+ts*.2)
		ellipse(dst, x+sway, y-h, ts*2.4, ts*1.1, rgb(0x7a4ad0))
		ellipse(dst, x+sway, y-h-ts*.2, ts*2.1, ts*.8, rgb(0x9a62e6))
		for i := 0; i < 5; i++ {
			sx := x + sway + (float64(i)-2)*ts*.8
			circ(dst, sx, y-h-ts*.3+math.Abs(float64(i)-2)*ts*.15, ts*.18, rgb(0x90ffe0))
			glow(dst, sx, y-h-ts*.3, ts*.8, rgb(0x60ffd0), .25)
		}
	case 2:
		c := rgb(0x5a9a5a)
		rrect(dst, x-ts*.35, y-h, ts*.7, h+ts*.2, ts*.35, c)
		rrect(dst, x-ts*1.3, y-h*.65, ts*.5, h*.35, ts*.25, c)
		rrect(dst, x-ts*1.3, y-h*.38, ts*1.1, ts*.45, ts*.22, c)
		rrect(dst, x+ts*.8, y-h*.8, ts*.5, h*.4, ts*.25, c)
		rrect(dst, x+ts*.2, y-h*.48, ts*1.1, ts*.45, ts*.22, c)
		circ(dst, x, y-h+ts*.1, ts*.2, rgb(0xff6080))
	}
}

// The star-walker: a little explorer in a round-helmeted suit.
func (g *Game) drawPlayer(dst *ebiten.Image) {
	p := &g.pl
	if g.inv0 > 0 && int(g.time*20)%2 == 0 {
		return
	}
	ts, f := g.ts, g.face
	cx, by := g.sx(p.X+p.W/2), g.sy(p.Y+p.H)
	sq := g.squash * 2
	sw, sh := 1+sq*.5, 1-sq*.5
	walk := 0.0
	if p.Ground && math.Abs(p.VX) > .5 {
		walk = math.Sin(g.time * 14)
	}
	suit, dark := rgb(0xeaf0f8), rgb(0xa8b4c8)
	U := ts * .9
	X := func(v float64) float64 { return cx + v*U*f*sw }
	Y := func(v float64) float64 { return by - v*U*sh }
	// legs
	for _, s := range []float64{-1, 1} {
		o := walk * s * .18
		if !p.Ground {
			o = s * .08
		}
		rrect(dst, X(-.1*f+o*f)-U*.1, Y(.45), U*.2, U*.45, U*.09, dark)
	}
	rrect(dst, X(-.42)-U*.13, Y(1.05), U*.26, U*.5, U*.1, rgb(0xe08040)) // backpack
	rrect(dst, cx-U*.3*sw, Y(1.1), U*.6*sw, U*.7*sh, U*.25, suit)
	rrect(dst, cx-U*.3*sw, Y(.62), U*.6*sw, U*.12, U*.05, rgb(0xe08040)) // belt
	circ(dst, cx+f*U*.02, Y(1.38), U*.42, suit)
	ellipse(dst, X(.14), Y(1.36), U*.28, U*.22, rgb(0x1e3a5a))
	ellipse(dst, X(.2), Y(1.42), U*.08, U*.05, color.RGBA{180, 230, 255, 255})
	circ(dst, X(-.1), Y(1.82), U*.05, rgb(0xff6060)) // antenna tip
	line(dst, X(-.1), Y(1.78), X(-.06), Y(1.62), U*.04, dark)
	// held item
	id := g.inv[g.sel].ID
	hx, hy := X(.2), Y(.85)
	if id != 0 && items[id].Kind != kMat {
		ang := -.6 * f
		if f < 0 {
			ang += math.Pi
		}
		if g.swing > 0 {
			k := 1 - g.swing/g.swingLen
			ang = g.swingDir + (k*2.2-1.1)*f
			if items[id].Kind == kSword {
				ox, oy := g.sx(p.X+p.W/2), g.sy(p.Y+p.H/2)
				a0 := g.swingDir - 1.1*f
				for i := 0; i < 8; i++ {
					t0, t1 := a0+(ang-a0)*float64(i)/8, a0+(ang-a0)*float64(i+1)/8
					poly(dst, alpha(items[id].Col, .06+.04*float64(i)), ox+math.Cos(t0)*ts*1.2, oy+math.Sin(t0)*ts*1.2, ox+math.Cos(t0)*ts*2.3, oy+math.Sin(t0)*ts*2.3,
						ox+math.Cos(t1)*ts*2.3, oy+math.Sin(t1)*ts*2.3, ox+math.Cos(t1)*ts*1.2, oy+math.Sin(t1)*ts*1.2)
				}
			}
		}
		g.drawIcon(dst, id, hx+math.Cos(ang)*U*.45, hy+math.Sin(ang)*U*.45, U*1.1, ang+math.Pi/4)
	}
	circ(dst, hx, hy, U*.12, suit)
}

func (g *Game) drawEnt(dst *ebiten.Image, e *Ent) {
	kd := kinds[e.K]
	ts := g.ts
	cx, cy := g.sx(e.X+e.W/2), g.sy(e.Y+e.H/2)
	w, h := e.W*ts, e.H*ts
	c := kd.Col
	if e.Hurt > 0 {
		c = shade(c, 1.6)
	}
	d := e.Dir
	eyes := func(x, y, r float64) {
		for _, s := range []float64{-1, 1} {
			ex := x + s*r*1.4 + d*r*.6
			circ(dst, ex, y, r, color.White)
			circ(dst, ex+d*r*.35, y+r*.1, r*.55, rgb(0x1a1424))
		}
	}
	flap := math.Sin(g.time*30) * .5
	switch e.K {
	case 0: // gloop
		st := math.Max(-.25, math.Min(.25, e.VY*.03))
		ellipse(dst, cx, cy+h*.1, w*.55*(1-st), h*.5*(1+st), c)
		ellipse(dst, cx-w*.15, cy-h*.1, w*.15, h*.1, alpha(rgb(0xffffff), .6))
		eyes(cx, cy, w*.1)
	case 1, 4, 5: // flyers
		if e.K == 5 {
			for i := 0; i < 4; i++ {
				a := g.time*6 + float64(i)*1.6
				circ(dst, cx+math.Cos(a)*w*.3, cy+math.Sin(a)*h*.3-h*.2, w*.28, alpha(rgb(0xffc040), .6))
			}
			circ(dst, cx, cy, w*.42, c)
			eyes(cx, cy, w*.09)
			break
		}
		ellipse(dst, cx-w*.25, cy-h*.4, w*.4, h*(.25+.2*flap), alpha(shade(c, 1.4), .6))
		ellipse(dst, cx+w*.25, cy-h*.4, w*.4, h*(.25-.2*flap), alpha(shade(c, 1.4), .6))
		ellipse(dst, cx, cy, w*.42, h*.45, c)
		eyes(cx, cy-h*.05, w*.1)
	case 2, 7: // tusker, thornback
		if e.K == 7 {
			for i := 0; i < 6; i++ {
				x := cx - w*.35 + float64(i)*w*.13
				poly(dst, rgb(0x5a8a3a), x-w*.06, cy-h*.25, x+d*w*.04, cy-h*.6, x+w*.06, cy-h*.25)
			}
		}
		for _, s := range []float64{-.25, .25} {
			lg := math.Sin(g.time*12+s*9) * w * .05 * math.Min(1, math.Abs(e.VX))
			rrect(dst, cx+s*w+lg-w*.06, cy+h*.1, w*.12, h*.4, w*.05, shade(c, .7))
		}
		ellipse(dst, cx, cy, w*.48, h*.38, c)
		circ(dst, cx+d*w*.38, cy-h*.05, h*.3, shade(c, 1.1))
		poly(dst, rgb(0xfff4e0), cx+d*w*.5, cy+h*.05, cx+d*w*.68, cy-h*.2, cx+d*w*.55, cy+h*.12)
		circ(dst, cx+d*w*.45, cy-h*.12, h*.06, rgb(0x1a1424))
	case 3, 8: // sporeling, spore queen
		if e.K == 8 {
			for i := 0; i < 5; i++ {
				x := cx + (float64(i)-2)*w*.18
				line(dst, x, cy, x+math.Sin(g.time*3+float64(i))*w*.1, cy+h*.5, w*.06, shade(c, .8))
			}
		} else {
			rrect(dst, cx-w*.22, cy-h*.1, w*.44, h*.6, w*.15, rgb(0xe8dcef))
		}
		ellipse(dst, cx, cy-h*.15, w*.55, h*.35, c)
		for i := 0; i < 4; i++ {
			circ(dst, cx+(float64(i)-1.5)*w*.25, cy-h*.25+math.Abs(float64(i)-1.5)*h*.05, w*.06, rgb(0x90ffe0))
		}
		eyes(cx, cy+h*.08, w*.08)
	case 6: // shardling
		for i := 0; i < 5; i++ {
			x := cx + (float64(i)-2)*w*.2
			hh := h * (.5 + .1*math.Abs(2-float64(i)))
			poly(dst, shade(c, .85+float64(i%2)*.3), x-w*.14, cy+h*.5, x, cy+h*.5-hh*1.4, x+w*.14, cy+h*.5)
		}
		eyes(cx, cy+h*.1, w*.08)
	case 9: // the fallen star
		pts := []float64{cx, cy}
		for i := 0; i <= 10; i++ {
			a := g.time*.8 + float64(i)*math.Pi/5
			r := w * []float64{.55, .25}[i%2]
			pts = append(pts, cx+math.Cos(a)*r, cy+math.Sin(a)*r)
		}
		glow(dst, cx, cy, w*1.6, c, .4)
		poly(dst, c, pts...)
		circ(dst, cx, cy, w*.2, rgb(0xfff8e0))
		eyes(cx, cy, w*.06)
	}
	if kd.AI < aiBoar && e.HP < kd.HP*(1+.12*float64(g.lv.idx)) {
		k := e.HP / (kd.HP * (1 + .12*float64(g.lv.idx)))
		rrect(dst, cx-w*.5, cy-h*.75, w, ts*.12, ts*.06, color.RGBA{0, 0, 0, 120})
		rrect(dst, cx-w*.5, cy-h*.75, w*k, ts*.12, ts*.06, rgb(0xff6060))
	}
}

// Item icons, drawn with vector shapes around (x,y) at size s, rotated by a.
func (g *Game) drawIcon(dst *ebiten.Image, id int, x, y, s, a float64) {
	ca, sa := math.Cos(a), math.Sin(a)
	P := func(pts ...float64) []float64 {
		out := make([]float64, len(pts))
		for i := 0; i < len(pts); i += 2 {
			out[i] = x + (pts[i]*ca-pts[i+1]*sa)*s
			out[i+1] = y + (pts[i]*sa+pts[i+1]*ca)*s
		}
		return out
	}
	L := func(x0, y0, x1, y1, w float64, c color.Color) {
		p := P(x0, y0, x1, y1)
		line(dst, p[0], p[1], p[2], p[3], w*s, c)
	}
	if id < 0 { // star shard
		pts := []float64{0, 0}
		for i := 0; i <= 8; i++ {
			r := []float64{.45, .16}[i%2]
			pts = append(pts, math.Cos(float64(i)*math.Pi/4+g.time)*r, math.Sin(float64(i)*math.Pi/4+g.time)*r)
		}
		glow(dst, x, y, s*1.2, rgb(0xffe080), .5)
		poly(dst, rgb(0xffe080), P(pts...)...)
		return
	}
	it := items[id]
	c := it.Col
	switch it.Kind {
	case kPick:
		L(-.35, .35, .3, -.3, .1, rgb(0x7a5030))
		L(-.42, -.08, -.02, -.36, .13, c)
		L(-.02, -.36, .4, -.04, .13, c)
	case kSword:
		L(-.42, .42, -.22, .22, .1, rgb(0x5a3a28))
		L(-.32, .1, -.1, .32, .08, shade(c, .7))
		poly(dst, c, P(-.24, .16, -.16, .24, .42, -.34, .48, -.48, .34, -.42)...)
		poly(dst, shade(c, 1.3), P(-.2, .2, .48, -.48, .34, -.42)...)
	case kWand:
		L(-.4, .4, .2, -.2, .09, rgb(0x6a4630))
		p := P(.28, -.28)
		glow(dst, p[0], p[1], s*.7, c, .6)
		circ(dst, p[0], p[1], s*.16, c)
	case kBomb:
		p := P(0, .08)
		circ(dst, p[0], p[1], s*.32, c)
		L(.15, -.15, .28, -.36, .06, rgb(0xa08060))
		q := P(.3, -.38)
		circ(dst, q[0], q[1], s*.08, rgb(0xffd040))
	case kHeal:
		p := P(0, .1)
		circ(dst, p[0], p[1], s*.3, c)
		L(0, -.15, 0, -.35, .16, rgb(0xd0e0f0))
		q := P(-.1, .02)
		circ(dst, q[0], q[1], s*.08, alpha(rgb(0xffffff), 180.0/255))
	case kArmor:
		poly(dst, c, P(0, -.3, .12, -.4, .38, -.32, .32, .1, 0, .4, -.32, .1, -.38, -.32, -.12, -.4)...)
		poly(dst, shade(c, .8), P(0, -.3, .12, -.4, .38, -.32, .32, .1, 0, .4)...)
	default:
		switch id {
		case itGel:
			ellipse(dst, x, y+s*.05, s*.35, s*.28, alpha(c, .9))
			circ(dst, x-s*.1, y-s*.05, s*.08, alpha(rgb(0xffffff), 200.0/255))
		case itWood:
			rrect(dst, x-s*.4, y-s*.18, s*.8, s*.36, s*.18, c)
			circ(dst, x+s*.32, y, s*.17, shade(c, 1.3))
		case itBerry:
			for _, b := range [][2]float64{{-.15, .1}, {.15, .1}, {0, -.12}} {
				circ(dst, x+b[0]*s, y+b[1]*s, s*.17, c)
			}
			L(0, -.25, .1, -.42, .06, rgb(0x5a9040))
		case itMeat, itRoast:
			L(.1, -.1, .38, -.38, .1, rgb(0xf0e8d8))
			ellipse(dst, x-s*.08, y+s*.08, s*.3, s*.24, c)
			circ(dst, x-s*.16, y, s*.08, shade(c, 1.25))
		case itFiber:
			for i := -1.0; i <= 1; i++ {
				L(i*.12, .4, i*.2, -.4, .07, c)
			}
		default:
			poly(dst, shade(c, .75), P(-.35, 0, -.15, -.35, .2, -.35, .38, 0, .2, .35, -.15, .35)...)
			poly(dst, c, P(-.2, -.05, -.08, -.25, .15, -.25, .25, 0, .1, .2)...)
			if id == itCrystal || id == itEmber {
				glow(dst, x, y, s*.8, c, .4)
			}
		}
	}
}
