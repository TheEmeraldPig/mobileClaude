package game

import (
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"sort"
	"strconv"
	"strings"
	"sync/atomic"

	"github.com/hajimehoshi/ebiten/v2"
)

// The launcher opens before the game on Windows. It checks this repo's GitHub releases tagged
// starfall-build-N, updates itself to the newest build (unless turned off), and lets the player
// pick any build, newer or older, to install and play. Other builds are kept in
// <data>/versions/<N>/Starfall.exe and run with --play, which skips their launcher.

var (
	Version      = "0" // build number, set by CI with -ldflags -X
	SkipLauncher bool  // --play
)

const releasesAPI = "https://api.github.com/repos/TheEmeraldPig/mobileClaude/releases?per_page=100"

type build struct {
	N         int
	Date, URL string
}

type launcher struct {
	builds  []build
	fetched chan []build
	status  string
	busy    bool
	got     atomic.Int64
	size    int64
	done    chan error
	after   func()
	page    int
}

func useLauncher() bool {
	return !SkipLauncher && (runtime.GOOS == "windows" || os.Getenv("STARFALL_LAUNCHER") == "1")
}

func (g *Game) startLauncher() {
	exe, _ := os.Executable()
	os.Remove(exe + ".old") // left over from the last self-update
	ebiten.SetFullscreen(false)
	g.st = stLaunch
	g.la.status = "Checking for builds..."
	g.la.fetched = make(chan []build, 1)
	go func() {
		var out []build
		req, _ := http.NewRequest("GET", releasesAPI, nil)
		req.Header.Set("User-Agent", "Starfall-launcher")
		if resp, err := http.DefaultClient.Do(req); err == nil {
			var rels []struct {
				Tag    string `json:"tag_name"`
				Date   string `json:"published_at"`
				Assets []struct {
					Name string `json:"name"`
					URL  string `json:"browser_download_url"`
				} `json:"assets"`
			}
			json.NewDecoder(resp.Body).Decode(&rels)
			resp.Body.Close()
			for _, r := range rels {
				n, err := strconv.Atoi(strings.TrimPrefix(r.Tag, "starfall-build-"))
				for _, a := range r.Assets {
					if err == nil && a.Name == "Starfall.exe" && strings.HasPrefix(r.Tag, "starfall-build-") {
						out = append(out, build{n, r.Date[:min(10, len(r.Date))], a.URL})
					}
				}
			}
			sort.Slice(out, func(i, j int) bool { return out[i].N > out[j].N })
		}
		g.la.fetched <- out
	}()
}

func myBuild() int { n, _ := strconv.Atoi(Version); return n }

// target is the build Play starts: the pinned one, or the newest.
func (g *Game) target() int {
	if g.meta.Pin != 0 || len(g.la.builds) == 0 {
		return max(g.meta.Pin, 0)
	}
	return g.la.builds[0].N
}

func versionExe(n int) string {
	return filepath.Join(filepath.Dir(savePath()), "versions", strconv.Itoa(n), "Starfall.exe")
}

func (g *Game) download(b build, dst string, then func()) {
	la := &g.la
	la.busy, la.size, la.after = true, 0, then
	la.got.Store(0)
	la.done = make(chan error, 1)
	la.status = fmt.Sprintf("Downloading build %d...", b.N)
	go func() {
		err := func() error {
			resp, err := http.Get(b.URL)
			if err != nil {
				return err
			}
			defer resp.Body.Close()
			if resp.StatusCode != 200 {
				return fmt.Errorf("server said %s", resp.Status)
			}
			la.size = resp.ContentLength
			os.MkdirAll(filepath.Dir(dst), 0o755)
			f, err := os.Create(dst + ".part")
			if err != nil {
				return err
			}
			_, err = io.Copy(f, io.TeeReader(resp.Body, counter{&la.got}))
			f.Close()
			if err != nil {
				return err
			}
			return os.Rename(dst+".part", dst)
		}()
		la.done <- err
	}()
}

type counter struct{ n *atomic.Int64 }

func (c counter) Write(p []byte) (int, error) { c.n.Add(int64(len(p))); return len(p), nil }

func run(path string, args ...string) {
	if exec.Command(path, args...).Start() == nil {
		os.Exit(0)
	}
}

// play starts the chosen build: this one in place, a newer "latest" by replacing this exe,
// any other from the versions folder.
func (g *Game) play() {
	t := g.target()
	if t == 0 || t == myBuild() {
		g.st = stTitle
		ebiten.SetFullscreen(g.meta.Fullscreen)
		return
	}
	var b build
	for _, x := range g.la.builds {
		if x.N == t {
			b = x
		}
	}
	if g.meta.Pin == 0 && t > myBuild() {
		g.selfUpdate(b)
		return
	}
	p := versionExe(t)
	if _, err := os.Stat(p); err == nil {
		run(p, "--play")
		return
	}
	if b.URL == "" {
		g.la.status = "That build isn't available."
		return
	}
	g.download(b, p, func() { run(p, "--play") })
}

func (g *Game) selfUpdate(b build) {
	exe, _ := os.Executable()
	g.download(b, exe+".new", func() {
		// Windows lets a running exe be renamed, so the new one takes its place
		if os.Rename(exe, exe+".old") == nil && os.Rename(exe+".new", exe) == nil {
			run(exe)
		}
		g.la.status = "Couldn't replace Starfall.exe; playing that build from the versions folder."
		p := versionExe(b.N)
		os.MkdirAll(filepath.Dir(p), 0o755)
		if os.Rename(exe+".new", p) == nil {
			run(p, "--play")
		}
	})
}

func (g *Game) updateLauncher() {
	la := &g.la
	select {
	case la.builds = <-la.fetched:
		switch {
		case len(la.builds) == 0:
			la.status = "Couldn't reach GitHub. You can still play this build."
		case la.builds[0].N > myBuild() && g.meta.Pin == 0 && !g.meta.NoAutoUpdate:
			g.selfUpdate(la.builds[0])
		case la.builds[0].N > myBuild():
			la.status = fmt.Sprintf("Build %d is available.", la.builds[0].N)
		default:
			la.status = "Up to date."
		}
	case err := <-la.done:
		la.busy = false
		if err != nil {
			la.status = "Download failed: " + err.Error()
		} else {
			la.after()
			la.status = "Couldn't start that build."
		}
	default:
	}
	if la.busy && la.size > 0 {
		la.status = fmt.Sprintf("Downloading... %d%%", la.got.Load()*100/la.size)
	}
}

func (g *Game) drawLauncher(dst *ebiten.Image) {
	W, H, u := float64(g.W), float64(g.H), g.u()
	la := &g.la
	g.panel(dst, u*20, u*20, W*.42, H-u*40)
	x := u * 40
	g.text(dst, "STARFALL", x, u*58, u*40, rgb(0xfff2c0), 0)
	g.text(dst, "Launcher  ·  this is build "+Version, x, u*92, u*14, rgb(0xc8d8ff), 0)
	g.text(dst, la.status, x, u*122, u*13, gold, 0)
	bw := W*.42 - u*40
	tl := "Play latest"
	if g.meta.Pin != 0 {
		tl = fmt.Sprintf("Play build %d", g.meta.Pin)
	}
	if g.button(dst, tl, x, u*146, bw, u*52, !la.busy) {
		g.play()
	}
	onOff := map[bool]string{true: "On", false: "Off"}
	if g.button(dst, "Auto-update: "+onOff[!g.meta.NoAutoUpdate], x, u*214, bw, u*40, !la.busy) {
		g.meta.NoAutoUpdate = !g.meta.NoAutoUpdate
		g.Save()
	}
	if g.button(dst, "Start full screen: "+onOff[g.meta.Fullscreen], x, u*264, bw, u*40, !la.busy) {
		g.meta.Fullscreen = !g.meta.Fullscreen
		g.Save()
	}
	for i, t := range []string{"Auto-update installs the newest build", "when the launcher opens. Use a build on", "the right to stay on it, or to go back."} {
		g.text(dst, t, x, u*322+float64(i)*u*16, u*11, rgb(0x98a8c8), 0)
	}
	// build list
	lx, lw := W*.42+u*44, W*.58-u*64
	g.panel(dst, lx, u*20, lw, H-u*40)
	g.text(dst, "Versions", lx+u*20, u*46, u*20, rgb(0xffffff), 0)
	rows := []build{{N: 0}}
	rows = append(rows, la.builds...)
	per := max(1, int((H-u*150)/(u*42)))
	la.page = max(0, min(la.page, (len(rows)-1)/per))
	for i := la.page * per; i < min(len(rows), (la.page+1)*per); i++ {
		b := rows[i]
		y := u*70 + float64(i-la.page*per)*u*42
		label := "Latest (always the newest build)"
		if b.N != 0 {
			label = fmt.Sprintf("Build %d   %s", b.N, b.Date)
			if b.N == myBuild() {
				label += "   (this one)"
			} else if _, err := os.Stat(versionExe(b.N)); err == nil {
				label += "   (installed)"
			}
		}
		if b.N == g.meta.Pin {
			rrect(dst, lx+u*12, y-u*2, lw-u*24, u*38, u*10, alpha(gold, .35))
		}
		g.text(dst, label, lx+u*24, y+u*17, u*13, rgb(0xffffff), 0)
		if b.N != g.meta.Pin && g.button(dst, "Use", lx+lw-u*96, y+u*2, u*76, u*30, !la.busy) {
			g.meta.Pin = b.N
			g.Save()
		}
	}
	if la.page > 0 && g.button(dst, "Newer", lx+u*20, H-u*70, u*100, u*34, true) {
		la.page--
	}
	if (la.page+1)*per < len(rows) && g.button(dst, "Older", lx+lw-u*120, H-u*70, u*100, u*34, true) {
		la.page++
	}
}
