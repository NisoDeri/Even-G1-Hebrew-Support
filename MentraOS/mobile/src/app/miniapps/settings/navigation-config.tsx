import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, Platform, TouchableOpacity, Dimensions, TextInput, Linking, ActivityIndicator} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"

const {width: SCREEN_WIDTH} = Dimensions.get("window")

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

export default function NavigationConfigScreen() {
  const {theme} = useAppTheme()
  const {goBack} = useNavigationHistory()

  const [navEnabled, setNavEnabled] = useSetting(SETTINGS.navigation_enabled.key)
  const [isActive, setIsActive] = useState(false)
  const [travelMode, setTravelMode] = useState<"walking" | "cycling" | "driving">("walking")
  const [origin, setOrigin] = useState("Current Location")
  const [destination, setDestination] = useState("")
  const [isStarting, setIsStarting] = useState(false)
  const [mapPreview, setMapPreview] = useState<string | null>(null)

  useEffect(() => {
    checkActiveState()
  }, [])

  const checkActiveState = async () => {
    try {
      const active = await CoreModule.isNavigationActive()
      setIsActive(active)
    } catch {}
  }

  const toggleNav = async (value: boolean) => {
    try {
      if (value) await CoreModule.activateNavigation()
      else await CoreModule.deactivateNavigation()
      setIsActive(value)
      setNavEnabled(value)
      Toast.show({type: value ? "success" : "info", text1: value ? "Navigation activated" : "Navigation deactivated"})
    } catch {
      Toast.show({type: "error", text1: "Failed to toggle navigation"})
    }
  }

  const handleStart = async () => {
    if (!destination.trim()) {
      Toast.show({type: "error", text1: "Please enter a destination"})
      return
    }
    setIsStarting(true)
    try {
      await CoreModule.activateNavigation()
      setIsActive(true)
      setNavEnabled(true)
      Toast.show({type: "success", text1: "Navigation started", text2: `Navigating to ${destination}`})
    } catch {
      Toast.show({type: "error", text1: "Failed to start navigation"})
    } finally {
      setIsStarting(false)
    }
  }

  const handleStop = async () => {
    try {
      await CoreModule.deactivateNavigation()
      setIsActive(false)
      setNavEnabled(false)
      setMapPreview(null)
      Toast.show({type: "info", text1: "Navigation stopped"})
    } catch {
      Toast.show({type: "error", text1: "Failed to stop navigation"})
    }
  }

  const openGoogleMaps = () => {
    const dest = encodeURIComponent(destination || "")
    const modeMap = {walking: "w", cycling: "b", driving: "d"}
    const url = dest
      ? `google.navigation:q=${dest}&mode=${modeMap[travelMode]}`
      : "geo:0,0"
    Linking.openURL(url).catch(() => {
      Toast.show({type: "error", text1: "Google Maps not installed"})
    })
  }

  const openWaze = () => {
    const dest = encodeURIComponent(destination || "")
    const url = dest
      ? `waze://?q=${dest}&navigate=yes`
      : "waze://"
    Linking.openURL(url).catch(() => {
      Toast.show({type: "error", text1: "Waze not installed"})
    })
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

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Navigate" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}} keyboardShouldPersistTaps="handled">
        {/* Search / Destination Input */}
        <View style={{marginTop: 12}}>
          <View style={{
            backgroundColor: "#2C2C2E",
            borderRadius: 12,
            overflow: "hidden",
          }}>
            <View style={{
              flexDirection: "row", alignItems: "center", gap: 10,
              paddingHorizontal: 14, paddingVertical: 10,
              borderBottomWidth: 0.5, borderBottomColor: "#333",
            }}>
              <View style={{
                width: 8, height: 8, borderRadius: 4,
                borderWidth: 2, borderColor: "#FEF991",
              }} />
              <TextInput
                value={origin}
                onChangeText={setOrigin}
                placeholder="Your location"
                placeholderTextColor="#888"
                style={{color: "#E8E8E8", fontSize: 14, flex: 1, padding: 0}}
              />
            </View>
            <View style={{
              flexDirection: "row", alignItems: "center", gap: 10,
              paddingHorizontal: 14, paddingVertical: 10,
            }}>
              <View style={{
                width: 8, height: 8, borderRadius: 4,
                backgroundColor: "#FF4444",
              }} />
              <TextInput
                value={destination}
                onChangeText={setDestination}
                placeholder="Enter destination address"
                placeholderTextColor="#888"
                style={{color: "#E8E8E8", fontSize: 14, flex: 1, padding: 0}}
                returnKeyType="go"
                onSubmitEditing={handleStart}
              />
            </View>
          </View>
        </View>

        {/* Map Preview */}
        <View style={{
          backgroundColor: "#1A1A1A",
          borderRadius: 12,
          marginTop: 12,
          height: 280,
          justifyContent: "center",
          alignItems: "center",
          overflow: "hidden",
        }}>
          {mapPreview ? (
            <View style={{width: "100%", height: "100%", justifyContent: "center", alignItems: "center"}}>
              {/* Display map preview BMP from native */}
              <View style={{width: 288, height: 68, backgroundColor: "#111", borderRadius: 4, justifyContent: "center", alignItems: "center"}}>
                <Text style={{color: "#4ADE80", fontSize: 10}}>Map Preview</Text>
              </View>
            </View>
          ) : (
            <View style={{
              width: "100%", height: "100%",
              justifyContent: "center", alignItems: "center",
            }}>
              <View style={{
                width: 60, height: 60, borderRadius: 30,
                borderWidth: 3, borderColor: "#3B82F680",
                backgroundColor: "#3B82F620",
                justifyContent: "center", alignItems: "center",
              }}>
                <View style={{width: 12, height: 12, borderRadius: 6, backgroundColor: "#3B82F6"}} />
              </View>
              <Text style={{color: "#555", fontSize: 11, marginTop: 12}}>
                {isActive ? "Navigation active on glasses" : "Enter a destination to start"}
              </Text>
            </View>
          )}
        </View>

        {/* Travel Mode */}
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
                <Text style={{
                  color: selected ? "#FEF991" : "#E8E8E8",
                  fontSize: 14, fontWeight: "600",
                }}>{labels[mode]}</Text>
              </TouchableOpacity>
            )
          })}
        </View>

        {/* Start / Stop Button */}
        {isActive ? (
          <TouchableOpacity
            onPress={handleStop}
            style={{
              backgroundColor: "#442222",
              borderRadius: 12,
              padding: 16,
              alignItems: "center",
              marginTop: 12,
              flexDirection: "row",
              justifyContent: "center",
              gap: 8,
            }}>
            <Icon name="x" size={18} color="#FF6666" />
            <Text style={{color: "#FF6666", fontSize: 16, fontWeight: "500"}}>Stop Navigation</Text>
          </TouchableOpacity>
        ) : (
          <TouchableOpacity
            onPress={handleStart}
            disabled={isStarting || !destination.trim()}
            style={{
              backgroundColor: destination.trim() ? "#007AFF" : "#2C2C2E",
              borderRadius: 12,
              padding: 16,
              alignItems: "center",
              marginTop: 12,
              flexDirection: "row",
              justifyContent: "center",
              gap: 8,
              opacity: isStarting ? 0.6 : 1,
            }}>
            {isStarting ? (
              <ActivityIndicator size="small" color="#FFF" />
            ) : (
              <Icon name="arrow-right" size={18} color={destination.trim() ? "#FFF" : "#888"} />
            )}
            <Text style={{color: destination.trim() ? "#FFF" : "#888", fontSize: 16, fontWeight: "500"}}>Start</Text>
          </TouchableOpacity>
        )}

        {/* Navigation Toggle */}
        <SectionHeader title="Settings" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{
            flexDirection: "row", justifyContent: "space-between", alignItems: "center",
            paddingVertical: 14, paddingHorizontal: 16,
            borderBottomWidth: 0.5, borderBottomColor: "#333",
          }}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={{color: "#E8E8E8", fontSize: 15}}>Navigation on Glasses</Text>
              <Text style={{color: "#666", fontSize: 12, marginTop: 2}}>
                Display turn-by-turn and map on G1
              </Text>
            </View>
            <Switch value={isActive} onValueChange={toggleNav} />
          </View>
        </View>

        {/* Open in External Apps */}
        <SectionHeader title="Open in App" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <TouchableOpacity
            onPress={openGoogleMaps}
            style={{
              flexDirection: "row", alignItems: "center", justifyContent: "space-between",
              paddingVertical: 14, paddingHorizontal: 16,
              borderBottomWidth: 0.5, borderBottomColor: "#333",
            }}>
            <View style={{flexDirection: "row", alignItems: "center", gap: 12}}>
              <Icon name="map-pin" size={20} color="#4ADE80" />
              <Text style={{color: "#E8E8E8", fontSize: 15}}>Google Maps</Text>
            </View>
            <Icon name="chevron-right" size={16} color="#555" />
          </TouchableOpacity>
          <TouchableOpacity
            onPress={openWaze}
            style={{
              flexDirection: "row", alignItems: "center", justifyContent: "space-between",
              paddingVertical: 14, paddingHorizontal: 16,
            }}>
            <View style={{flexDirection: "row", alignItems: "center", gap: 12}}>
              <Icon name="map-pin" size={20} color="#3B82F6" />
              <Text style={{color: "#E8E8E8", fontSize: 15}}>Waze</Text>
            </View>
            <Icon name="chevron-right" size={16} color="#555" />
          </TouchableOpacity>
        </View>

        {/* Display Info */}
        <SectionHeader title="Display Modes" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "600", marginBottom: 8}}>Turn-by-turn</Text>
          <Text style={{color: "#888", fontSize: 12, lineHeight: 18}}>
            Direction arrow, street name, distance, ETA on left.{"\n"}
            Map sketch with route on right.
          </Text>
          <View style={{height: 1, backgroundColor: "#333", marginVertical: 12}} />
          <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "600", marginBottom: 8}}>Map overview</Text>
          <Text style={{color: "#888", fontSize: 12, lineHeight: 18}}>
            Look up to see a wider map view with full route visible.
          </Text>
        </View>

        {/* Hebrew Support Note */}
        <View style={{padding: 8, marginTop: 12}}>
          <Text style={{fontSize: 12, color: "#666", lineHeight: 18}}>
            Hebrew street names are fully supported through the bitmap rendering pipeline.
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
