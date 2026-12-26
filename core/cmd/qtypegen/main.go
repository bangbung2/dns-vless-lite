// Command qtypegen prints the QTYPE table in the shapes the other layers need.
//
// The Android app, the shared protocol module and the shell checker cannot
// import Go, so their tables are generated from dns.QTypes and checked back
// against it by TestGeneratedTablesMatchAndroid. Run:
//
//	go run ./cmd/qtypegen java   > fragment
//	go run ./cmd/qtypegen shell
//	go run ./cmd/qtypegen go
package main

import (
	"fmt"
	"os"
	"sort"
	"strings"

	"dnsvlesslite/dns"
)

func main() {
	mode := "shell"
	if len(os.Args) > 1 {
		mode = os.Args[1]
	}
	switch mode {
	case "java":
		java()
	case "shell":
		shell()
	case "go":
		for _, q := range sorted() {
			fmt.Printf("%-10s %5d  %-8s %v\n", q.Name, q.Code, q.Class, q.Safe)
		}
	default:
		fmt.Fprintln(os.Stderr, "usage: qtypegen [java|shell|go]")
		os.Exit(2)
	}
}

// sorted returns every type by ascending code, which is the order the Java map
// and the shell checker use.
func sorted() []dns.QType {
	out := append([]dns.QType(nil), dns.QTypes...)
	sort.Slice(out, func(i, j int) bool { return out[i].Code < out[j].Code })
	return out
}

// carriers returns only the types that can carry tunnel payload, in table order
// so the recommended carriers stay at the top of the picker.
func carriers() []dns.QType {
	var out []dns.QType
	for _, q := range dns.QTypes {
		if q.Class != dns.CarrierNone {
			out = append(out, q)
		}
	}
	return out
}

func java() {
	all := sorted()
	var names, codes []string
	for _, q := range all {
		names = append(names, fmt.Sprintf("%q", q.Name))
		codes = append(codes, fmt.Sprint(q.Code))
	}
	fmt.Println("  String[] names={")
	fmt.Println(wrap(names, "   ", 96))
	fmt.Println("  };")
	fmt.Println("  int[] codes={")
	fmt.Println(wrap(codes, "   ", 96))
	fmt.Println("  };")
	fmt.Println()
	var types []string
	for _, q := range carriers() {
		types = append(types, fmt.Sprintf("%q", q.Name))
	}
	fmt.Println("  static final String[] TYPES={")
	fmt.Println(wrap(types, "   ", 96))
	fmt.Println("  };")
}

func wrap(items []string, indent string, width int) string {
	var b strings.Builder
	line := indent
	for i, it := range items {
		piece := it
		if i < len(items)-1 {
			piece += ","
		}
		if len(line)+len(piece)+1 > width && strings.TrimSpace(line) != "" {
			b.WriteString(line + "\n")
			line = indent
		}
		if strings.TrimSpace(line) != "" {
			line += " "
		}
		line += piece
	}
	b.WriteString(line)
	return b.String()
}

func shell() {
	fmt.Println("# name code class")
	for _, q := range sorted() {
		class := q.Class.String()
		if q.Class == dns.CarrierNone {
			class = "none"
		}
		fmt.Printf("%s %d %s\n", q.Name, q.Code, class)
	}
}
