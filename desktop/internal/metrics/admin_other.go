//go:build !windows

package metrics

import "os"

func isAdmin() bool { return os.Geteuid() == 0 }
