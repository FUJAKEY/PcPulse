//go:build !windows

package metrics

import "os/exec"

func hideWindow(c *exec.Cmd) {}
