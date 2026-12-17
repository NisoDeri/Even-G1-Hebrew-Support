import CoreModule from "core"
import {useState, useEffect, useCallback} from "react"
import {View, ScrollView, Platform, TouchableOpacity, TextInput, Linking} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon, Switch} from "@/components/ignite"
import GlassesDisplayMirror from "@/components/mirror/GlassesDisplayMirror"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {SETTINGS, useSetting} from "@/stores/settings"

type NavStatus = {
  active: boolean
  navigating: boolean
  direction: string
  instruction: string
  distance: string
  eta: string
  hasIcon: boolean
  gpsTrail: boolean
  hasPosition: boolean
}

const EMPTY_STATUS: NavStatus = {
  active: false,
  navigating: false,
  direction: "",
  instruction: "",
  distance: "",
  eta: "",
  hasIcon: false,
  gpsTrail: false,
  hasPosition: false,
}

type TravelMode = "walking" | "cycling" | "driving"

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

function Row({title, subtitle, value, onChange, last}: {
  title: string
  subtitle: string
  value: boolean
  onChange: (v: boolean) => void
  last?: boolean
}) {
  return (
    <View
      style={{
        flexDirection: "row",
        justifyContent: "space-between",
        alignItems: "center",
        paddingVertical: 14,
        paddingHorizontal: 16,
        borderBottomWidth: last ? 0 : 0.5,
        borderBottomColor: "#333",
      }}>
      <View style={{flex: 1, marginRight: 12}}>
        <Text style={{color: "#E8E8E8", fontSize: 15}}>{title}</Text>
        <Text style={{color: "#666", fontSize: 12, marginTop: 2}}>{subtitle}</Text>
      </View>
      <Switch value={value} onValueChange={onChange} />
    </View>
  )
}

/**
 * Navigation on the G1.
 *
 * Routes come from Google Maps or Waze: their turn-by-turn notification is mirrored to the
 * glasses (maneuver arrow, distance, Hebrew instruction, ETA). This screen starts the route in
 * the navigation app, shows live status, and holds the navigation settings.
 */
export default function NavigationConfigScreen() {
  const {goBack} = useNavigationHistory()

  const [navEnabled, setNavEnabled] = useSetting<boolean>(SETTINGS.navigation_enabled.key)
  const [gpsTrail, setGpsTrail] = useSetting<boolean>(SETTINGS.navigation_gps_trail.key)
  const [sampleLog, setSampleLog] = useSetting<boolean>(SETTINGS.nav_sample_log.key)
  const [travelMode, setTravelMode] = useState<TravelMode>("driving")
  const [destination, setDestination] = useState("")
  const [status, setStatus] = useState<NavStatus>(EMPTY_STATUS)

  const refreshStatus = useCallback(async () => {
    try {
      setStatus({...EMPTY_STATUS, ...(await CoreModule.getNavigationStatus())})
    } catch {}
  }, [])

  useEffect(() => {
    refreshStatus()
    const sub = CoreModule.addListener("navigation_update", (event: any) => {
      setStatus({...EMPTY_STATUS, ...event})
    })
    return () => sub.remove()
  }, [refreshStatus])

  const ensureActive = async () => {
    if (!navEnabled) setNavEnabled(true)
    try {
      await CoreModule.activateNavigation()
    } catch {}
  }

  const toggleNav = async (value: boolean) => {
    setNavEnabled(value)
    try {
      if (value) await CoreModule.activateNavigation()
      else await CoreModule.deactivateNavigation()
    } catch {
      Toast.show({type: "error", text1: "Failed to toggle navigation"})
    }
    refreshStatus()
  }

  const startGoogleMaps = async () => {
    await ensureActive()
    const dest = encodeURIComponent(destination.trim())
    const modeMap: Record<TravelMode, string> = {walking: "w", cycling: "b", driving: "d"}
    const url = dest ? `google.navigation:q=${dest}&mode=${modeMap[travelMode]}` : "geo:0,0"
    Linking.openURL(url).catch(() => Toast.show({type: "error", text1: "Google Maps is not installed"}))
  }

  const startWaze = async () => {
    await ensureActive()
    const dest = encodeURIComponent(destination.trim())
    const url = dest ? `https://waze.com/ul?q=${dest}&navigate=yes` : "https://waze.com/ul"
    Linking.openURL(url).catch(() => Toast.show({type: "error", text1: "Waze is not installed"}))
  }

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Navigate" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: "#888", textAlign: "center"}}>
            Navigation requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  const statusLine = !status.active
    ? "Navigation on glasses is off"
    : status.navigating
      ? [status.distance, status.instruction].filter(Boolean).join("  ·  ")
      : "Waiting for a route in Google Maps or Waze"

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Navigate" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView
        style={{flex: 1}}
        contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}
        keyboardShouldPersistTaps="handled">
        {/* Live status + what the glasses show */}
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 14, marginTop: 12}}>
          <View style={{flexDirection: "row", alignItems: "center", gap: 8}}>
            <View
              style={{
                width: 8,
                height: 8,
                borderRadius: 4,
                backgroundColor: status.navigating ? "#4ADE80" : status.active ? "#FEF991" : "#555",
              }}
            />
            <Text style={{color: "#E8E8E8", fontSize: 14, flex: 1}} numberOfLines={2}>
              {statusLine}
            </Text>
          </View>
          {status.navigating && !!status.eta && (
            <Text style={{color: "#888", fontSize: 12, marginTop: 6}} numberOfLines={1}>
              {status.eta}
            </Text>
          )}
          <View style={{marginTop: 12, borderRadius: 8, overflow: "hidden"}}>
            <GlassesDisplayMirror />
          </View>
        </View>

        {/* Destination */}
        <SectionHeader title="Start a route" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{flexDirection: "row", alignItems: "center", gap: 10, paddingHorizontal: 14, paddingVertical: 12}}>
            <View style={{width: 8, height: 8, borderRadius: 4, backgroundColor: "#FF4444"}} />
            <TextInput
              value={destination}
              onChangeText={setDestination}
              placeholder="Destination (address or place)"
              placeholderTextColor="#888"
              style={{color: "#E8E8E8", fontSize: 14, flex: 1, padding: 0, textAlign: "auto"}}
              returnKeyType="go"
              onSubmitEditing={startGoogleMaps}
            />
          </View>
        </View>

        <View style={{flexDirection: "row", gap: 8, marginTop: 12}}>
          {(["walking", "cycling", "driving"] as const).map((mode) => {
            const icons = {walking: "walk", cycling: "bike", driving: "car"} as const
            const labels = {walking: "Walking", cycling: "Cycling", driving: "Driving"} as const
            const selected = travelMode === mode
            return (
              <TouchableOpacity
                key={mode}
                onPress={() => setTravelMode(mode)}
                style={{
                  flex: 1,
                  backgroundColor: selected ? "#3A3820" : "#2C2C2E",
                  borderRadius: 12,
                  paddingVertical: 14,
                  flexDirection: "row",
                  alignItems: "center",
                  justifyContent: "center",
                  gap: 8,
                }}>
                <Icon name={icons[mode]} size={18} color={selected ? "#FEF991" : "#888"} />
                <Text style={{color: selected ? "#FEF991" : "#E8E8E8", fontSize: 14, fontWeight: "600"}}>
                  {labels[mode]}
                </Text>
              </TouchableOpacity>
            )
          })}
        </View>

        <View style={{flexDirection: "row", gap: 8, marginTop: 12}}>
          <TouchableOpacity
            onPress={startGoogleMaps}
            style={{
              flex: 1,
              backgroundColor: "#007AFF",
              borderRadius: 12,
              padding: 16,
              alignItems: "center",
              flexDirection: "row",
              justifyContent: "center",
              gap: 8,
            }}>
            <Icon name="map-pin" size={18} color="#FFF" />
            <Text style={{color: "#FFF", fontSize: 15, fontWeight: "500"}}>Google Maps</Text>
          </TouchableOpacity>
          <TouchableOpacity
            onPress={startWaze}
            style={{
              flex: 1,
              backgroundColor: "#2C2C2E",
              borderRadius: 12,
              padding: 16,
              alignItems: "center",
              flexDirection: "row",
              justifyContent: "center",
              gap: 8,
            }}>
            <Icon name="map-pin" size={18} color="#3B82F6" />
            <Text style={{color: "#E8E8E8", fontSize: 15, fontWeight: "500"}}>Waze</Text>
          </TouchableOpacity>
        </View>
        {status.active && (
          <TouchableOpacity onPress={() => toggleNav(false)} style={{alignItems: "center", padding: 12}}>
            <Text style={{color: "#FF6666", fontSize: 14}}>Stop showing navigation on glasses</Text>
          </TouchableOpacity>
        )}

        {/* Settings */}
        <SectionHeader title="Settings" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <Row
            title="Navigation on glasses"
            subtitle="Mirror Google Maps / Waze turn-by-turn to the G1"
            value={!!navEnabled}
            onChange={toggleNav}
          />
          <Row
            title="GPS trail map on head-up"
            subtitle="Adds a small map of your recent track. Uses GPS (battery)."
            value={!!gpsTrail}
            onChange={(v) => setGpsTrail(v)}
          />
          <Row
            title="Record navigation samples"
            subtitle="Debug: saves raw Maps/Waze notifications + icons to the phone"
            value={!!sampleLog}
            onChange={(v) => setSampleLog(v)}
            last
          />
        </View>

        {/* How it works */}
        <SectionHeader title="On the glasses" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "600", marginBottom: 6}}>Turn card</Text>
          <Text style={{color: "#888", fontSize: 12, lineHeight: 18}}>
            Maneuver arrow, distance to the turn, the instruction in Hebrew or English, and ETA. The card updates
            when the instruction or the distance step changes, so the glasses are not rewritten every second.
          </Text>
          <View style={{height: 1, backgroundColor: "#333", marginVertical: 12}} />
          <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "600", marginBottom: 6}}>Gestures</Text>
          <Text style={{color: "#888", fontSize: 12, lineHeight: 18}}>
            Look up: overview (with the trail map if enabled). Tap: toggle overview. Double tap: hide until the next
            instruction. Notifications still pop up over navigation.
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
