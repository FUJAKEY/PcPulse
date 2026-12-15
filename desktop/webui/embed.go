// Package webui embeds the desktop user interface.
package webui

import "embed"

//go:embed dist
var FS embed.FS
