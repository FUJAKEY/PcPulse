using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;

namespace PcPulse.Sensors
{
    /// <summary>Tiny dependency-free JSON writer.</summary>
    internal sealed class Json
    {
        private readonly StringBuilder _sb = new StringBuilder(4096);
        private readonly Stack<bool> _needComma = new Stack<bool>();
        private bool _afterName;

        private void Sep()
        {
            if (_afterName) { _afterName = false; return; }
            if (_needComma.Count > 0)
            {
                if (_needComma.Pop()) _sb.Append(',');
                _needComma.Push(true);
            }
        }

        public Json Obj() { Sep(); _sb.Append('{'); _needComma.Push(false); return this; }
        public Json End() { _needComma.Pop(); _sb.Append('}'); return this; }
        public Json Arr() { Sep(); _sb.Append('['); _needComma.Push(false); return this; }
        public Json EndArr() { _needComma.Pop(); _sb.Append(']'); return this; }

        public Json Name(string n)
        {
            Sep();
            WriteString(n);
            _sb.Append(':');
            _afterName = true;
            return this;
        }

        private void WriteString(string s)
        {
            _sb.Append('"');
            foreach (char c in s)
            {
                switch (c)
                {
                    case '"': _sb.Append("\\\""); break;
                    case '\\': _sb.Append("\\\\"); break;
                    case '\n': _sb.Append("\\n"); break;
                    case '\r': _sb.Append("\\r"); break;
                    case '\t': _sb.Append("\\t"); break;
                    default:
                        if (c < 0x20) _sb.Append("\\u").Append(((int)c).ToString("x4"));
                        else _sb.Append(c);
                        break;
                }
            }
            _sb.Append('"');
        }

        public Json Str(string v)
        {
            Sep();
            if (v == null) _sb.Append("null"); else WriteString(v.Trim());
            return this;
        }

        public Json Num(double? v, int digits = 1)
        {
            Sep();
            if (v == null || double.IsNaN(v.Value) || double.IsInfinity(v.Value)) _sb.Append("null");
            else _sb.Append(Math.Round(v.Value, digits).ToString("0.###", CultureInfo.InvariantCulture));
            return this;
        }

        public Json Int(long v) { Sep(); _sb.Append(v.ToString(CultureInfo.InvariantCulture)); return this; }
        public Json Bool(bool v) { Sep(); _sb.Append(v ? "true" : "false"); return this; }
        public Json Null() { Sep(); _sb.Append("null"); return this; }

        // property helpers
        public Json P(string n, string v) { if (v == null) return this; return Name(n).Str(v); }
        public Json P(string n, double? v, int digits = 1) { if (v == null || double.IsNaN(v.Value)) return this; return Name(n).Num(v, digits); }
        public Json P(string n, long v) { return Name(n).Int(v); }
        public Json P(string n, bool v) { return Name(n).Bool(v); }

        public override string ToString() { return _sb.ToString(); }
    }
}
