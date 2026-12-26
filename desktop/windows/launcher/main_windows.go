// FlashCard ProMax Windows launcher. MIT; see the project LICENSE.
package main

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

const url = "http://127.0.0.1:8765"
const appName = "FlashCard ProMax"
const product = "FlashCard ProMax Desktop"
const noWindow = 0x08000000

var client = &http.Client{Timeout: 1200 * time.Millisecond, Transport: &http.Transport{Proxy: nil, DisableKeepAlives: true}, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}
var kernel = syscall.NewLazyDLL("kernel32.dll")
var user32 = syscall.NewLazyDLL("user32.dll")
var shell32 = syscall.NewLazyDLL("shell32.dll")

func utf16(s string) *uint16 { p, _ := syscall.UTF16PtrFromString(s); return p }
func message(s string) {
	user32.NewProc("MessageBoxW").Call(0, uintptr(unsafe.Pointer(utf16(s))), uintptr(unsafe.Pointer(utf16(appName))), 0x10|0x40000)
}
func lock() (func(), error) {
	h, _, e := kernel.NewProc("CreateMutexW").Call(0, 0, uintptr(unsafe.Pointer(utf16("Local\\FlashCardProMaxLauncherV1"))))
	if h == 0 {
		return nil, e
	}
	r, _, _ := kernel.NewProc("WaitForSingleObject").Call(h, 45000)
	if r != 0 && r != 0x80 {
		kernel.NewProc("CloseHandle").Call(h)
		return nil, errors.New("Another FlashCard ProMax startup is still running. Please try again.")
	}
	return func() { kernel.NewProc("ReleaseMutex").Call(h); kernel.NewProc("CloseHandle").Call(h) }, nil
}

type status struct {
	Product string
	Version string
	Managed bool
	Matched bool
}

func getStatus(key string) (status, error) {
	var s status
	req, _ := http.NewRequest("GET", url+"/api/desktop-status", nil)
	req.Header.Set("X-Flashcard-Instance", key)
	r, e := client.Do(req)
	if e != nil {
		return s, e
	}
	defer r.Body.Close()
	if r.StatusCode != 200 {
		return s, fmt.Errorf("unexpected service status %d", r.StatusCode)
	}
	e = json.NewDecoder(r.Body).Decode(&s)
	return s, e
}
func occupied() bool {
	c, e := net.DialTimeout("tcp", "127.0.0.1:8765", 250*time.Millisecond)
	if e != nil {
		return false
	}
	c.Close()
	return true
}
func keyFor(dir string) (string, error) {
	file := filepath.Join(dir, "launcher.key")
	b, e := os.ReadFile(file)
	if e == nil {
		k := strings.TrimSpace(string(b))
		if len(k) == 64 {
			if _, e = hex.DecodeString(k); e == nil {
				return k, nil
			}
		}
		return "", errors.New("Invalid launcher key. Restore the installed data folder or contact support.")
	}
	if !os.IsNotExist(e) {
		return "", e
	}
	rb := make([]byte, 32)
	if _, e = rand.Read(rb); e != nil {
		return "", e
	}
	k := hex.EncodeToString(rb)
	if e = os.WriteFile(file, []byte(k), 0600); e != nil {
		return "", e
	}
	return k, nil
}
func paths() (string, string, error) {
	exe, e := os.Executable()
	if e != nil {
		return "", "", e
	}
	local := os.Getenv("LOCALAPPDATA")
	if local == "" {
		return "", "", errors.New("Windows LocalAppData folder is unavailable.")
	}
	data := filepath.Join(local, appName, "data")
	if e = os.MkdirAll(data, 0700); e != nil {
		return "", "", e
	}
	return filepath.Dir(exe), data, nil
}
func stop(key string) error {
	if !occupied() {
		return nil
	}
	s, e := getStatus(key)
	if e != nil || s.Product != product || !s.Managed || !s.Matched {
		return errors.New("The port is used by a different application. Close the previous FlashCard ProMax terminal or other service before installing.")
	}
	req, _ := http.NewRequest("POST", url+"/api/desktop-stop", nil)
	req.Header.Set("X-Flashcard-Local", "1")
	req.Header.Set("X-Flashcard-Instance", key)
	r, e := client.Do(req)
	if e != nil {
		return e
	}
	r.Body.Close()
	if r.StatusCode != 200 {
		return fmt.Errorf("The service did not stop (%d).", r.StatusCode)
	}
	for i := 0; i < 40; i++ {
		if !occupied() {
			return nil
		}
		time.Sleep(250 * time.Millisecond)
	}
	return errors.New("The service is still running. Close it in Settings and try again.")
}
func browser() error {
	// Reuse the user's installed Chrome or Edge profile and its speech engine.
	// App mode hides normal browser toolbars. Nothing is downloaded or signed in.
	var candidates []string
	for _, name := range []string{"Google\\Chrome\\Application\\chrome.exe", "Microsoft\\Edge\\Application\\msedge.exe"} {
		for _, env := range []string{"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"} {
			if base := os.Getenv(env); base != "" {
				candidates = append(candidates, filepath.Join(base, name))
			}
		}
	}
	for _, p := range candidates {
		if f, e := os.Stat(p); e == nil && !f.IsDir() {
			c := exec.Command(p, "--app="+url, "--no-first-run")
			c.SysProcAttr = &syscall.SysProcAttr{}
			if c.Start() == nil {
				c.Process.Release()
				return nil
			}
		}
	}
	result, _, _ := shell32.NewProc("ShellExecuteW").Call(0, uintptr(unsafe.Pointer(utf16("open"))), uintptr(unsafe.Pointer(utf16(url))), 0, 0, 1)
	if result <= 32 {
		return fmt.Errorf("Unable to open a browser. Open %s in Chrome or Edge.", url)
	}
	return nil
}
func start(root, data, key string) error {
	if occupied() {
		s, e := getStatus(key)
		if e == nil && s.Product == product && s.Managed && s.Matched {
			return browser()
		}
		return errors.New("Port 8765 is already in use. Close any old FlashCard ProMax terminal or other service and open this app again.")
	}
	server := filepath.Join(root, "app", "server.mjs")
	node := filepath.Join(root, "runtime", "node.exe")
	for _, p := range []string{server, node} {
		if _, e := os.Stat(p); e != nil {
			return fmt.Errorf("Installation incomplete. Run the installer again. Missing: %s", filepath.Base(p))
		}
	}
	logPath := filepath.Join(data, "desktop-service.log")
	log, e := os.OpenFile(logPath, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0600)
	if e != nil {
		return e
	}
	defer log.Close()
	c := exec.Command(node, server, "--installed")
	c.Dir = filepath.Dir(server)
	c.Stdout = log
	c.Stderr = log
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: noWindow}
	for _, v := range os.Environ() {
		n := strings.ToUpper(strings.SplitN(v, "=", 2)[0])
		switch n {
		case "FLASHCARD_DATA", "FLASHCARD_PORT", "FLASHCARD_SYNC_PORT", "FLASHCARD_LAUNCHER_KEY", "NODE_OPTIONS", "NODE_PATH":
		default:
			c.Env = append(c.Env, v)
		}
	}
	c.Env = append(c.Env, "FLASHCARD_DATA="+data, "FLASHCARD_PORT=8765", "FLASHCARD_SYNC_PORT=8766", "FLASHCARD_LAUNCHER_KEY="+key)
	if e = c.Start(); e != nil {
		return fmt.Errorf("Unable to start the local study service: %w", e)
	}
	defer c.Process.Release()
	for i := 0; i < 80; i++ {
		s, e := getStatus(key)
		if e == nil && s.Product == product && s.Managed && s.Matched {
			return browser()
		}
		time.Sleep(250 * time.Millisecond)
	}
	// Kill only the exact child started above, never an arbitrary process.
	c.Process.Kill()
	return fmt.Errorf("The local study service did not start. Please run the installer again or inspect %s.", logPath)
}
func main() {
	release, e := lock()
	if e != nil {
		message(e.Error())
		os.Exit(1)
	}
	defer release()
	root, data, e := paths()
	if e == nil {
		var key string
		key, e = keyFor(data)
		if e == nil {
			if len(os.Args) == 2 && os.Args[1] == "--stop" {
				e = stop(key)
			} else {
				e = start(root, data, key)
			}
		}
	}
	if e != nil {
		message(e.Error())
		release()
		os.Exit(1)
	}
}
