package game

import (
	"bytes"
	"math"
	"math/rand"
	"os"
	"sync/atomic"

	"github.com/hajimehoshi/ebiten/v2/audio"
)

// All sound is synthesised at start-up: no audio files.

const sr = 44100

var (
	actx   *audio.Context
	sfx    = map[string][]byte{}
	songs  [5]atomic.Pointer[[]byte]
	lastAt = map[string]int{}
)

func mtof(m float64) float64 { return 440 * math.Pow(2, (m-69)/12) }

// tone slides from f0 to f1 Hz over dur seconds with a fading envelope.
// wave: 0 sine, 1 soft square, 2 noise (f sets how coarse it is).
func tone(f0, f1, dur, vol float64, wave int) []float64 {
	n := int(dur * sr)
	out := make([]float64, n)
	ph, nv, last := 0.0, 0.0, -1
	for i := range out {
		t := float64(i) / float64(n)
		ph += (f0 + (f1-f0)*t) / sr
		var v float64
		switch wave {
		case 0:
			v = math.Sin(2 * math.Pi * ph)
		case 1:
			v = math.Tanh(4*math.Sin(2*math.Pi*ph)) * .5
		default:
			if int(ph) != last {
				last, nv = int(ph), rand.Float64()*2-1
			}
			v = nv
		}
		out[i] = v * vol * math.Min(1, float64(i)/(.004*sr)) * (1 - t) * (1 - t)
	}
	return out
}

// mix adds the sounds together, each starting at its offset in seconds.
func mix(parts ...any) []float64 {
	var out []float64
	for i := 0; i < len(parts); i += 2 {
		at, s := int(parts[i].(float64)*sr), parts[i+1].([]float64)
		for len(out) < at+len(s) {
			out = append(out, 0)
		}
		for j, v := range s {
			out[at+j] += v
		}
	}
	return out
}

func pcm(f []float64) []byte {
	b := make([]byte, len(f)*4)
	for i, v := range f {
		s := int16(math.Max(-1, math.Min(1, v)) * 32767)
		b[i*4], b[i*4+1], b[i*4+2], b[i*4+3] = byte(s), byte(s>>8), byte(s), byte(s>>8)
	}
	return b
}

func initSound() {
	if os.Getenv("STARFALL_NOAUDIO") != "" {
		return
	}
	actx = audio.NewContext(sr)
	arp := func(vol float64, ms ...float64) []float64 {
		var p []any
		for i, m := range ms {
			p = append(p, float64(i)*.07, tone(mtof(m), mtof(m), .25, vol, 0))
		}
		return mix(p...)
	}
	for k, s := range map[string][]float64{
		"jump":   tone(260, 520, .12, .18, 1),
		"swing":  tone(2600, 700, .09, .1, 2),
		"hit":    mix(0., tone(1400, 200, .1, .3, 2), 0., tone(220, 80, .12, .35, 0)),
		"chop":   mix(0., tone(500, 300, .09, .25, 2), 0., tone(170, 120, .1, .35, 0)),
		"rock":   mix(0., tone(2400, 900, .07, .2, 2), 0., tone(400, 300, .06, .2, 0)),
		"break":  mix(0., tone(900, 150, .25, .35, 2), 0., tone(140, 60, .25, .35, 0)),
		"pick":   tone(900, 1350, .08, .18, 0),
		"coin":   mix(0., tone(1320, 1320, .08, .15, 0), .06, tone(1760, 1760, .14, .15, 0)),
		"hurt":   mix(0., tone(330, 110, .22, .25, 1), 0., tone(600, 100, .15, .15, 2)),
		"kill":   mix(0., tone(700, 90, .3, .3, 2), 0., tone(300, 60, .25, .25, 0)),
		"boom":   mix(0., tone(300, 30, .7, .6, 2), 0., tone(90, 30, .6, .6, 0)),
		"cast":   mix(0., tone(500, 1600, .2, .18, 0), 0., tone(5000, 3000, .2, .05, 2)),
		"eat":    mix(0., tone(300, 200, .06, .2, 2), .1, tone(280, 180, .06, .2, 2)),
		"heal":   arp(.16, 72, 76, 79, 84),
		"craft":  arp(.18, 67, 72, 76),
		"fail":   mix(0., tone(200, 150, .15, .2, 1), .12, tone(160, 110, .2, .2, 1)),
		"level":  arp(.18, 60, 64, 67, 72, 76, 79, 84),
		"portal": mix(0., tone(200, 900, .6, .2, 0), .1, tone(300, 1200, .5, .12, 0)),
		"click":  tone(1100, 900, .03, .15, 0),
		"die":    mix(0., tone(400, 60, 1.2, .3, 1), 0., tone(300, 40, 1, .2, 2)),
	} {
		sfx[k] = pcm(s)
	}
	go func() { // 0-2 biomes, 3 boss, 4 title
		major, minor, desert := []int{0, 2, 4, 7, 9}, []int{0, 3, 5, 7, 10}, []int{0, 1, 4, 5, 7, 8, 10}
		tunes := []struct {
			seed        int64
			bpm, root   float64
			scale, prog []int
		}{{11, 100, 60, major, []int{0, 3, 1, 2}}, {23, 80, 57, minor, []int{0, 2, 3, 1}},
			{37, 92, 52, desert, []int{0, 0, 5, 4}}, {41, 140, 50, desert, []int{0, 1, 0, 5}}, {5, 76, 62, major, []int{0, 3, 2, 4}}}
		for _, i := range []int{4, 0, 1, 2, 3} {
			t := tunes[i]
			s := song(t.seed, t.bpm, t.root, t.scale, t.prog)
			songs[i].Store(&s)
		}
	}()
}

func (g *Game) sound(name string) {
	if actx == nil || g.meta.Mute || g.frame-lastAt[name] < 3 {
		return
	}
	lastAt[name] = g.frame
	p := actx.NewPlayerFromBytes(sfx[name])
	p.SetVolume(.7)
	p.Play()
}

// song builds a seamless 8-bar loop from a seed, a root note, a scale and a chord progression.
func song(seed int64, bpm, root float64, scale, prog []int) []byte {
	r := rand.New(rand.NewSource(seed))
	beat := 60 / bpm
	n := int(32 * beat * sr)
	out := make([]float64, n)
	put := func(at float64, s []float64, env func(float64) float64) {
		i0 := int(at * sr)
		for i, v := range s {
			out[(i0+i)%n] += v * env(float64(i)/float64(len(s)))
		}
	}
	flat := func(float64) float64 { return 1 }
	swell := func(t float64) float64 { return math.Sin(math.Pi*t) / math.Max(.05, (1-t)*(1-t)) }
	note := func(d int) float64 {
		o := int(math.Floor(float64(d) / float64(len(scale))))
		return mtof(root + float64(12*o+scale[d-o*len(scale)]))
	}
	mel := len(scale)
	for bar := 0; bar < 8; bar++ {
		c, t0 := prog[bar%len(prog)], float64(bar*4)*beat
		for _, d := range []int{0, 2, 4} { // soft pad
			f := note(c + d)
			put(t0, tone(f, f, 4*beat, .045, 0), swell)
		}
		for _, b := range []float64{0, 2, 2.5} { // bass
			f := note(c-2*len(scale)) * (1 + b2f(b == 2.5))
			put(t0+b*beat, tone(f, f, 1.6*beat, .22, 0), flat)
		}
		for e := 0; e < 8; e++ { // melody, with an echo
			if r.Float64() > .6 && e%2 == 1 || r.Float64() < .15 {
				continue
			}
			if mel += r.Intn(5) - 2; e%4 == 0 {
				mel = c + len(scale) + 2*r.Intn(3)
			}
			mel = max(len(scale), min(mel, 3*len(scale)-1))
			f := note(mel)
			s := mix(0., tone(f, f, 1.2*beat, .1, 0), 0., tone(2*f, 2*f, .5*beat, .03, 0))
			put(t0+float64(e)*beat/2, s, flat)
			put(t0+float64(e)*beat/2+.75*beat, s, func(float64) float64 { return .35 })
		}
	}
	return pcm(out)
}

func b2f(b bool) float64 {
	if b {
		return 1
	}
	return 0
}

var musicP *audio.Player
var musicID = -1

// music keeps the right loop playing: 0-2 biomes, 3 boss, 4 title.
func (g *Game) music() {
	want := 4
	if g.lv != nil && (g.st == stPlay || g.st == stMap || g.st == stOver) {
		want = g.lv.biome
		if g.lv.boss {
			want = 3
		}
	}
	if actx == nil || g.st == stLaunch {
		want = -1
	}
	if musicP != nil {
		musicP.SetVolume(.45 * b2f(!g.meta.Mute))
	}
	if want == musicID {
		return
	}
	if musicP != nil {
		musicP.Close()
		musicP = nil
	}
	if musicID = want; want < 0 {
		return
	}
	b := songs[want].Load()
	if b == nil { // still being built
		musicID = -1
		return
	}
	musicP, _ = actx.NewPlayer(audio.NewInfiniteLoop(bytes.NewReader(*b), int64(len(*b))))
	musicP.SetVolume(.45 * b2f(!g.meta.Mute))
	musicP.Play()
}
