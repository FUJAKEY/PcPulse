using System;
using System.Text;
using System.Threading;

namespace PcPulse.Sensors
{
    internal static class Program
    {
        private static int Main(string[] args)
        {
            Console.OutputEncoding = new UTF8Encoding(false);
            bool info = false, once = false;
            int interval = 1000;
            for (int i = 0; i < args.Length; i++)
            {
                if (args[i] == "--info") info = true;
                else if (args[i] == "--once") once = true;
                else if (args[i] == "--interval" && i + 1 < args.Length) int.TryParse(args[++i], out interval);
            }

            if (info)
            {
                Console.Out.WriteLine(Info.Collect());
                return 0;
            }

            // exit when the parent closes our stdin
            var watcher = new Thread(() =>
            {
                try { while (Console.In.Read() >= 0) { } } catch { }
                Environment.Exit(0);
            }) { IsBackground = true };
            if (!once) watcher.Start();

            new Live(interval).Run();
            return 0;
        }
    }
}
