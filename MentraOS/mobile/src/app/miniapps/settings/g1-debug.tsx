import CoreModule from "core"
import {useCallback, useEffect, useRef, useState} from "react"
import {ScrollView, TextInput, TouchableOpacity, View} from "react-native"
import Toast from "react-native-toast-message"

import {Header, Screen, Switch, Text} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {SETTINGS, useSetting} from "@/stores/settings"

/**
 * G1 debug screen (review phase 0).
 *
 * Shows what the firmware and the app actually do, so bugs are diagnosed from bytes instead of
 * guesses: display owner (DisplayArbiter), BMP transfer results, flash writes per hour, the raw
 * TX/RX packet ring buffer and the last 0xF5 touch/head events. Also sends raw commands
 * (e.g. 0x39 screen state) and toggles the experiments.
 */

type Debug = Awaited<ReturnType<typeof CoreModule.getG1Debug>>

const PRESETS: {label: string; hex: string; side: "L" | "R" | "both"; note: string}[] = [
  {label: "Exit (0x18)", hex: "18", side: "both", note: "Leave current screen"},
  {label: "Battery (0x2C)", hex: "2C 01", side: "both", note: "Reply 2C 66 <pct>"},
  // 0x39 carries a u16 LE length; a bare "39" gets status FF. Reply: 39 04 00 00 00 <screen id>
  {label: "Screen state (0x39)", hex: "39 04 00 00", side: "both", note: "Byte 5 = current screen id"},
  {label: "Firmware (0x6E)", hex: "6E 74", side: "L", note: "Version text"},
]

function Card({title, children}: {title: string; children: React.ReactNode}) {
  return (
    <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 14, marginTop: 12}}>
      <Text style={{color: "#AAA", fontSize: 12, fontWeight: "600", marginBottom: 8}}>{title}</Text>
      {children}
    </View>
  )
}

function Stat({label, value, warn}: {label: string; value: string | number; warn?: boolean}) {
  return (
    <View style={{flexDirection: "row", justifyContent: "space-between", paddingVertical: 3}}>
      <Text style={{color: "#888", fontSize: 13}}>{label}</Text>
      <Text style={{color: warn ? "#FF8A8A" : "#E8E8E8", fontSize: 13, fontFamily: "monospace"}}>{String(value)}</Text>
    </View>
  )
}

function ToggleRow({label, sub, value, onChange}: {label: string; sub: string; value: boolean; onChange: (v: boolean) => void}) {
  return (
    <View style={{flexDirection: "row", alignItems: "center", paddingVertical: 8}}>
      <View style={{flex: 1, marginRight: 8}}>
        <Text style={{color: "#E8E8E8", fontSize: 14}}>{label}</Text>
        <Text style={{color: "#666", fontSize: 11}}>{sub}</Text>
      </View>
      <Switch value={value} onValueChange={onChange} />
    </View>
  )
}

function ChoiceRow<T extends number | boolean | string>({
  label,
  options,
  value,
  onChange,
}: {
  label: string
  options: {label: string; value: T}[]
  value: T
  onChange: (v: T) => void
}) {
  return (
    <View style={{flexDirection: "row", alignItems: "center", paddingVertical: 4, gap: 6}}>
      <Text style={{color: "#888", fontSize: 12, width: 92}}>{label}</Text>
      {options.map((o) => (
        <TouchableOpacity
          key={String(o.value)}
          onPress={() => onChange(o.value)}
          style={{backgroundColor: value === o.value ? "#3A3820" : "#3A3A3C", borderRadius: 8, paddingHorizontal: 10, paddingVertical: 6}}>
          <Text style={{color: value === o.value ? "#FEF991" : "#E8E8E8", fontSize: 12}}>{o.label}</Text>
        </TouchableOpacity>
      ))}
    </View>
  )
}

export default function G1DebugScreen() {
  const {goBack} = useNavigationHistory()
  const [info, setInfo] = useState<Debug | null>(null)
  const [paused, setPaused] = useState(false)
  const [hex, setHex] = useState("39 04 00 00")
  const [side, setSide] = useState<"L" | "R" | "both">("both")
  const [reply, setReply] = useState("")
  const [rawLog, setRawLog] = useSetting<boolean>(SETTINGS.g1_raw_log.key)
  const [navSamples, setNavSamples] = useSetting<boolean>(SETTINGS.nav_sample_log.key)
  const [disparity, setDisparity] = useSetting<boolean>(SETTINGS.g1_depth_disparity.key)
  const [chunkDelay, setChunkDelay] = useSetting<number>(SETTINGS.g1_bmp_chunk_delay_ms.key)
  const [crcWait, setCrcWait] = useSetting<number>(SETTINGS.g1_bmp_crc_wait_ms.key)
  const [chunkAck, setChunkAck] = useSetting<boolean>(SETTINGS.g1_bmp_chunk_ack.key)
  const [stressSectors, setStressSectors] = useSetting<string>(SETTINGS.g1_stress_sectors.key)
  const timer = useRef<ReturnType<typeof setInterval> | null>(null)

  const refresh = useCallback(async () => {
    try {
      setInfo(await CoreModule.getG1Debug())
    } catch (e) {
      // native module missing on iOS / old build
    }
  }, [])

  useEffect(() => {
    refresh()
    if (!paused) timer.current = setInterval(refresh, 1000)
    return () => {
      if (timer.current) clearInterval(timer.current)
    }
  }, [paused, refresh])

  const send = async (h = hex, s = side) => {
    setReply("…")
    try {
      setReply(await CoreModule.sendG1RawCommand(h, s))
    } catch (e: any) {
      setReply(`error: ${e?.message ?? e}`)
    }
  }

  const a = info?.arbiter
  return (
    <Screen preset="fixed" className="px-0">
      <Header title="G1 Debug" leftIcon="chevron-left" onLeftPress={goBack} />
      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        <Card title="DISPLAY OWNER (arbiter)">
          <Stat label="Connected" value={info?.connected ? "yes" : "no"} warn={!info?.connected} />
          <Stat label="Owner" value={a?.owner ?? "-"} />
          <Stat label="Claims" value={(a?.claims ?? []).join(", ") || "none"} />
          <Stat label="Head up" value={a?.headUp ? "yes" : "no"} />
          <Stat label="Frames sent / deduped" value={`${a?.framesSent ?? 0} / ${a?.framesDeduped ?? 0}`} />
          <Stat label="Coalesced / dropped" value={`${a?.framesCoalesced ?? 0} / ${a?.framesDropped ?? 0}`} />
          <Text style={{color: "#777", fontSize: 11, marginTop: 6}}>{a?.lastEvent ?? ""}</Text>
        </Card>

        <Card title="BMP TRANSPORT">
          <Stat label="OK / failed" value={`${info?.bmpOk ?? 0} / ${info?.bmpFailed ?? 0}`} warn={(info?.bmpFailed ?? 0) > 0} />
          <Stat label="Recoveries (reset + retry)" value={info?.bmpRecoveries ?? 0} />
          <Stat label="Write retries / failures" value={`${info?.writeRetries ?? 0} / ${info?.writeFailures ?? 0}`} />
          <Stat label="Last transfer" value={`${info?.lastBmpMs ?? 0} ms`} />
          <Stat
            label="Flash writes, last hour"
            value={info?.flashWritesLastHour ?? 0}
            warn={(info?.flashWritesLastHour ?? 0) > 240}
          />
          {!!info?.lastBmpError && (
            <Text style={{color: "#FF8A8A", fontSize: 11, marginTop: 6}}>Last error: {info.lastBmpError}</Text>
          )}
        </Card>

        <Card title="PHASE 1 GATE: BMP STRESS TEST">
          <Text style={{color: "#888", fontSize: 12, marginBottom: 8}}>
            200 full-screen images, one per second. Pass = 0 failed and 0 timeouts. Midway, walk out of
            Bluetooth range and come back: transfers must recover without restarting the app.
          </Text>
          <Stat label="Progress" value={`${info?.stress?.sent ?? 0} / ${info?.stress?.total ?? 0}${info?.stress?.running ? " (running)" : ""}`} />
          <Stat label="OK / failed / timeouts" value={`${info?.stress?.ok ?? 0} / ${info?.stress?.failed ?? 0} / ${info?.stress?.timeouts ?? 0}`} warn={(info?.stress?.failed ?? 0) + (info?.stress?.timeouts ?? 0) > 0} />
          <Stat label="Recoveries" value={info?.stress?.recoveries ?? 0} />
          <Stat label="Avg / max transfer" value={`${info?.stress?.avgMs ?? 0} / ${info?.stress?.maxMs ?? 0} ms`} />
          {!!info?.stress?.lastError && <Text style={{color: "#FF8A8A", fontSize: 11}}>{info.stress.lastError}</Text>}
          <Text style={{color: "#888", fontSize: 12, marginTop: 8}}>Pacing (applies to every BMP transfer)</Text>
          <ChoiceRow
            label="Chunk delay"
            options={[0, 5, 15, 30].map((v) => ({label: `${v} ms`, value: v}))}
            value={Number(chunkDelay ?? 5)}
            onChange={(v) => setChunkDelay(v)}
          />
          <ChoiceRow
            label="CRC after end"
            options={[0, 2000, 2300, 2600, 3000].map((v) => ({label: v === 0 ? "0" : `${(v / 1000).toFixed(1)}s`, value: v}))}
            value={Number(crcWait ?? 2600)}
            onChange={(v) => setCrcWait(v)}
          />
          <ChoiceRow
            label="Chunk writes"
            options={[
              {label: "no ack", value: false},
              {label: "acked", value: true},
            ]}
            value={!!chunkAck}
            onChange={(v) => setChunkAck(v)}
          />
          <ChoiceRow
            label="Test frames change"
            options={[
              {label: "all", value: "all"},
              {label: "top", value: "top"},
              {label: "mid", value: "middle"},
              {label: "bottom", value: "bottom"},
              {label: "text", value: "text"},
            ]}
            value={stressSectors ?? "all"}
            onChange={(v) => setStressSectors(v)}
          />
          <View style={{flexDirection: "row", gap: 8, marginTop: 8}}>
            <TouchableOpacity
              onPress={() => CoreModule.startG1StressTest(200, 1000)}
              style={{backgroundColor: "#007AFF", borderRadius: 8, padding: 8}}>
              <Text style={{color: "#FFF", fontSize: 12}}>Start 200 @ 1/s</Text>
            </TouchableOpacity>
            <TouchableOpacity
              onPress={() => CoreModule.startG1StressTest(10, 1000)}
              style={{backgroundColor: "#3A3A3C", borderRadius: 8, padding: 8}}>
              <Text style={{color: "#E8E8E8", fontSize: 12}}>Quick 10</Text>
            </TouchableOpacity>
            <TouchableOpacity onPress={() => CoreModule.stopG1StressTest()} style={{backgroundColor: "#442222", borderRadius: 8, padding: 8}}>
              <Text style={{color: "#FF6666", fontSize: 12}}>Stop</Text>
            </TouchableOpacity>
          </View>
        </Card>

        <Card title="NAVIGATION">
          <Stat label="Listening" value={info?.navigation?.active ? "yes" : "no"} />
          <Stat label="Navigating" value={info?.navigation?.navigating ? "yes" : "no"} />
          <Stat label="Direction" value={info?.navigation?.direction || "-"} />
          <Text style={{color: "#E8E8E8", fontSize: 12, marginTop: 4}} numberOfLines={2}>
            {[info?.navigation?.distance, info?.navigation?.instruction].filter(Boolean).join(" · ")}
          </Text>
        </Card>

        <Card title="RAW COMMAND">
          <View style={{flexDirection: "row", flexWrap: "wrap", gap: 6, marginBottom: 8}}>
            {PRESETS.map((p) => (
              <TouchableOpacity
                key={p.label}
                onPress={() => {
                  setHex(p.hex)
                  setSide(p.side)
                  send(p.hex, p.side)
                }}
                style={{backgroundColor: "#3A3A3C", borderRadius: 8, paddingHorizontal: 10, paddingVertical: 6}}>
                <Text style={{color: "#E8E8E8", fontSize: 12}}>{p.label}</Text>
              </TouchableOpacity>
            ))}
          </View>
          <View style={{flexDirection: "row", gap: 8, alignItems: "center"}}>
            <TextInput
              value={hex}
              onChangeText={setHex}
              placeholder="hex, e.g. 39"
              placeholderTextColor="#666"
              autoCapitalize="characters"
              style={{flex: 1, color: "#E8E8E8", backgroundColor: "#1C1C1E", borderRadius: 8, padding: 8, fontFamily: "monospace"}}
            />
            {(["L", "R", "both"] as const).map((s) => (
              <TouchableOpacity
                key={s}
                onPress={() => setSide(s)}
                style={{backgroundColor: side === s ? "#3A3820" : "#3A3A3C", borderRadius: 8, padding: 8}}>
                <Text style={{color: side === s ? "#FEF991" : "#E8E8E8", fontSize: 12}}>{s}</Text>
              </TouchableOpacity>
            ))}
            <TouchableOpacity onPress={() => send()} style={{backgroundColor: "#007AFF", borderRadius: 8, padding: 8}}>
              <Text style={{color: "#FFF", fontSize: 12}}>Send</Text>
            </TouchableOpacity>
          </View>
          {!!reply && (
            <Text selectable style={{color: "#4ADE80", fontSize: 12, fontFamily: "monospace", marginTop: 8}}>
              {reply}
            </Text>
          )}
          <Text style={{color: "#666", fontSize: 11, marginTop: 6}}>
            Screen state L: {info?.screenStateLeft || "-"}
            {"\n"}Screen state R: {info?.screenStateRight || "-"}
          </Text>
        </Card>

        <Card title="EXPERIMENTS & LOGGING">
          <ToggleRow
            label="Raw TX/RX log"
            sub="Writes every packet (hex) to logcat, tag G1RAW"
            value={!!rawLog}
            onChange={(v) => setRawLog(v)}
          />
          <ToggleRow
            label="Record navigation samples"
            sub="Android/data/com.mentra.mentra/files/nav_samples"
            value={!!navSamples}
            onChange={(v) => setNavSamples(v)}
          />
          <ToggleRow
            label="Depth by eye disparity"
            sub="Experimental: shifts each eye's image by the depth setting"
            value={!!disparity}
            onChange={(v) => setDisparity(v)}
          />
        </Card>

        <Card title={`TOUCH / HEAD EVENTS (0xF5), newest last`}>
          {(info?.f5Events ?? []).slice(-12).map((l, i) => (
            <Text key={i} selectable style={{color: "#CCC", fontSize: 11, fontFamily: "monospace"}}>
              {l}
            </Text>
          ))}
          {(info?.f5Events ?? []).length === 0 && <Text style={{color: "#666", fontSize: 12}}>none yet</Text>}
        </Card>

        <Card title="PACKETS (newest last)">
          <View style={{flexDirection: "row", gap: 8, marginBottom: 8}}>
            <TouchableOpacity onPress={() => setPaused(!paused)} style={{backgroundColor: "#3A3A3C", borderRadius: 8, padding: 8}}>
              <Text style={{color: "#E8E8E8", fontSize: 12}}>{paused ? "Resume" : "Pause"}</Text>
            </TouchableOpacity>
            <TouchableOpacity
              onPress={async () => {
                await CoreModule.clearG1Debug()
                refresh()
                Toast.show({type: "info", text1: "Debug counters cleared"})
              }}
              style={{backgroundColor: "#3A3A3C", borderRadius: 8, padding: 8}}>
              <Text style={{color: "#E8E8E8", fontSize: 12}}>Clear</Text>
            </TouchableOpacity>
          </View>
          {(info?.packets ?? []).slice(-60).map((l, i) => (
            <Text key={i} selectable style={{color: l.includes(" TX ") ? "#9CC3FF" : "#CCC", fontSize: 10, fontFamily: "monospace"}}>
              {l}
            </Text>
          ))}
        </Card>
      </ScrollView>
    </Screen>
  )
}
