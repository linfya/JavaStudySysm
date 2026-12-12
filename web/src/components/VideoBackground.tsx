export function VideoBackground() {
  return (
    <div className="fixed inset-0 z-[-1] overflow-hidden bg-[#f7f8fc] dark:bg-[#090b12]">
      <div className="absolute inset-0 bg-[radial-gradient(circle_at_top,_rgba(59,130,246,0.12),_transparent_42%),linear-gradient(180deg,_rgba(255,255,255,0.98)_0%,_rgba(244,247,251,0.96)_48%,_rgba(238,242,247,0.94)_100%)] dark:bg-[radial-gradient(circle_at_top,_rgba(96,165,250,0.14),_transparent_36%),linear-gradient(180deg,_rgba(8,11,18,0.98)_0%,_rgba(11,15,24,0.96)_52%,_rgba(15,20,31,0.94)_100%)]" />
      <div className="absolute left-[-8%] top-[10%] h-64 w-64 rounded-full bg-sky-200/30 blur-3xl dark:bg-sky-500/10" />
      <div className="absolute right-[-6%] bottom-[8%] h-72 w-72 rounded-full bg-indigo-200/25 blur-3xl dark:bg-indigo-500/10" />
      <div className="absolute inset-0 opacity-[0.05] dark:opacity-[0.06] [background-image:linear-gradient(rgba(15,23,42,0.18)_1px,transparent_1px),linear-gradient(90deg,rgba(15,23,42,0.18)_1px,transparent_1px)] [background-size:32px_32px]" />
    </div>
  );
}
