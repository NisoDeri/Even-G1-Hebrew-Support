import {useFocusEffect} from "@react-navigation/native"
import {useCallback, useEffect, useRef, useState} from "react"
import {Platform, ScrollView, View, Image, TouchableOpacity, Dimensions, RefreshControl, Animated} from "react-native"
import {LinearGradient} from "expo-linear-gradient"

import {Icon, Text} from "@/components/ignite"
import {Screen} from "@/components/ignite"
import {useRefreshApplets} from "@/stores/applets"
import {SETTINGS, useSetting} from "@/stores/settings"
import {useGlassesStore} from "@/stores/glasses"
import {useCoreStore} from "@/stores/core"
import {useAppTheme} from "@/contexts/ThemeContext"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {attemptReconnectToDefaultWearable} from "@/effects/Reconnect"
import {useSaferAreaInsets} from "@/contexts/SaferAreaContext"
import {AppsGrid} from "@/components/home/AppsGrid"
import {PairGlassesCard} from "@/components/home/PairGlassesCard"
import {Group} from "@/components/ui"
import CoreStatusBar from "@/components/dev/CoreStatusBar"
import CoreModule from "core"
import {DeviceTypes} from "@/../../cloud/packages/types/src"
import {
  getEvenRealitiesG1Image,
  getGlassesImage,
  getGlassesOpenImage,
  getGlassesClosedImage,
} from "@/utils/getGlassesImage"

const {width: SCREEN_WIDTH} = Dimensions.get("window")
const TILE_GAP = 8
const TILE_WIDTH = (SCREEN_WIDTH - 32 - TILE_GAP) / 2

interface FeatureTileProps {
  icon: string
  label: string
  onPress: () => void
  wide?: boolean
  height?: number
  children?: React.ReactNode
  accentColor?: string
}

function FeatureTile({icon, label, onPress, wide, height = 100, children, accentColor}: FeatureTileProps) {
  const {theme} = useAppTheme()
  return (
    <TouchableOpacity
      onPress={onPress}
      activeOpacity={0.7}
      style={{
        width: wide ? SCREEN_WIDTH - 32 : TILE_WIDTH,
        height,
        backgroundColor: "#2C2C2E",
        borderRadius: 12,
        padding: 14,
        justifyContent: "space-between",
      }}>
      {children ? (
        children
      ) : (
        <>
          <Icon name={icon as any} size={24} color={accentColor || "#999"} />
          <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "500"}}>{label}</Text>
        </>
      )}
    </TouchableOpacity>
  )
}

function DistanceIndicator() {
  const [depthVal] = useSetting(SETTINGS.dashboard_depth.key)
  const depth = typeof depthVal === "number" ? depthVal : 5
  const meters = Math.round(1 + (depth - 1) * 0.5)
  const filled = depth

  return (
    <View style={{flexDirection: "row", alignItems: "center", gap: 6}}>
      <Text style={{color: "#666", fontSize: 10}}>Distance</Text>
      <Text style={{color: "#999", fontSize: 10}}>{meters}m</Text>
      <View style={{flexDirection: "row", gap: 2}}>
        {Array.from({length: 9}).map((_, i) => (
          <View key={i} style={{
            width: 6, height: 6, borderRadius: 1,
            backgroundColor: i < filled ? "#555" : "#333",
          }} />
        ))}
      </View>
    </View>
  )
}

export default function Homepage() {
  const refreshApplets = useRefreshApplets()
  const [defaultWearable] = useSetting(SETTINGS.default_wearable.key)
  const [debugCoreStatusBarEnabled] = useSetting(SETTINGS.debug_core_status_bar.key)
  const glassesConnected = useGlassesStore((state) => state.connected)
  const glassesFullyBooted = useGlassesStore((state) => state.fullyBooted)
  const glassesStyle = useGlassesStore((state) => state.style)
  const color = useGlassesStore((state) => state.color)
  const batteryLevel = useGlassesStore((state) => state.batteryLevel)
  const charging = useGlassesStore((state) => state.charging)
  const caseRemoved = useGlassesStore((state) => state.caseRemoved)
  const caseBatteryLevel = useGlassesStore((state) => state.caseBatteryLevel)
  const caseOpen = useGlassesStore((state) => state.caseOpen)
  const isSearching = useCoreStore((state) => state.searching)
  const hasAttemptedInitialConnect = useRef(false)
  const {push} = useNavigationHistory()
  const {theme} = useAppTheme()
  const insets = useSaferAreaInsets()
  const [silentMode, setSilentMode] = useState(false)
  const [notifCount, setNotifCount] = useState(0)
  const [refreshing, setRefreshing] = useState(false)
  const pulseAnim = useRef(new Animated.Value(1)).current

  useEffect(() => {
    const refreshNotifCount = async () => {
      try {
        const queue = await CoreModule.getHebrewNotificationQueue()
        setNotifCount(queue?.length ?? 0)
      } catch {}
    }
    refreshNotifCount()
    const interval = setInterval(refreshNotifCount, 5000)
    return () => clearInterval(interval)
  }, [])

  // K015: Pulse animation for "connecting" state
  useEffect(() => {
    if (isSearching) {
      const loop = Animated.loop(
        Animated.sequence([
          Animated.timing(pulseAnim, {toValue: 0.3, duration: 800, useNativeDriver: true}),
          Animated.timing(pulseAnim, {toValue: 1, duration: 800, useNativeDriver: true}),
        ])
      )
      loop.start()
      return () => loop.stop()
    } else {
      pulseAnim.setValue(1)
    }
  }, [isSearching])

  const onRefresh = useCallback(async () => {
    setRefreshing(true)
    try {
      await CoreModule.refreshDashboard()
      const queue = await CoreModule.getHebrewNotificationQueue()
      setNotifCount(queue?.length ?? 0)
    } catch {}
    refreshApplets()
    setRefreshing(false)
  }, [])

  useFocusEffect(
    useCallback(() => {
      refreshApplets()
    }, [refreshApplets]),
  )

  useEffect(() => {
    const attemptInitialConnect = async () => {
      if (hasAttemptedInitialConnect.current) return
      let attempted = await attemptReconnectToDefaultWearable()
      if (attempted) hasAttemptedInitialConnect.current = true
    }
    attemptInitialConnect()
  }, [glassesConnected, isSearching, defaultWearable])

  const getCurrentGlassesImage = () => {
    if (!defaultWearable) return null
    if (defaultWearable === DeviceTypes.G1) {
      let state = "folded"
      if (!caseRemoved) {
        state = caseOpen ? "case_open" : "case_close"
      }
      return getEvenRealitiesG1Image(glassesStyle, color, state, "l", true, caseBatteryLevel)
    }
    let image = getGlassesImage(defaultWearable)
    if (!caseRemoved) {
      image = caseOpen ? getGlassesOpenImage(defaultWearable) : getGlassesClosedImage(defaultWearable)
    }
    return image
  }

  const batteryIcon = charging
    ? "battery-charging"
    : batteryLevel >= 75
    ? "battery-3"
    : batteryLevel >= 50
    ? "battery-2"
    : batteryLevel >= 25
    ? "battery-1"
    : "battery-0"

  if (!defaultWearable) {
    return (
      <Screen preset="fixed" className="px-0" KeyboardAvoidingViewProps={{enabled: false}}>
        <View style={{paddingTop: insets.top + 16, paddingHorizontal: 16}}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginBottom: 24}}>
            <Text style={{fontSize: 22, fontWeight: "700", color: "#FFF"}}>Even G1 Hebrew</Text>
            <View style={{flexDirection: "row", gap: 12}}>
              <TouchableOpacity onPress={() => push("/miniapps/settings/notifications")}>
                <Icon name="bell" size={22} color="#999" />
              </TouchableOpacity>
              <TouchableOpacity onPress={() => push("/miniapps/settings/main")}>
                <Icon name="settings" size={22} color="#999" />
              </TouchableOpacity>
            </View>
          </View>
          <PairGlassesCard />
        </View>
      </Screen>
    )
  }

  return (
    <Screen preset="fixed" className="px-0" KeyboardAvoidingViewProps={{enabled: false}}>
      <ScrollView
        contentContainerStyle={{paddingBottom: 100}}
        showsVerticalScrollIndicator={false}
        style={{flex: 1}}
        refreshControl={
          <RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor="#FEF991" colors={["#FEF991"]} />
        }>
        <View style={{paddingTop: insets.top + 8, paddingHorizontal: 16}}>
          {debugCoreStatusBarEnabled && <CoreStatusBar />}

          {/* Header */}
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginBottom: 16}}>
            <Text style={{fontSize: 20, fontWeight: "700", color: "#FFF"}}>Even Realities</Text>
            <View style={{flexDirection: "row", gap: 12, alignItems: "center"}}>
              <TouchableOpacity onPress={() => push("/miniapps/settings/notifications")}>
                <View style={{position: "relative"}}>
                  <Icon name="bell" size={22} color="#999" />
                  {notifCount > 0 && (
                    <View style={{
                      position: "absolute", top: -4, right: -6,
                      backgroundColor: "#FF4444", borderRadius: 8,
                      minWidth: 16, height: 16, alignItems: "center", justifyContent: "center",
                    }}>
                      <Text style={{color: "#FFF", fontSize: 10, fontWeight: "700"}}>{notifCount}</Text>
                    </View>
                  )}
                </View>
              </TouchableOpacity>
              <TouchableOpacity onPress={() => push("/miniapps/settings/main")}>
                <Icon name="settings" size={22} color="#999" />
              </TouchableOpacity>
            </View>
          </View>

          {/* Glasses Mirror Preview */}
          <View style={{
            backgroundColor: "#000",
            borderRadius: 12,
            padding: 16,
            marginBottom: TILE_GAP,
            minHeight: 160,
          }}>
            <View style={{
              borderWidth: 1,
              borderColor: "#333",
              borderRadius: 8,
              padding: 12,
              minHeight: 100,
              justifyContent: "center",
            }}>
              {glassesConnected && glassesFullyBooted ? (
                <View>
                  <View style={{flexDirection: "row", justifyContent: "space-between"}}>
                    <View>
                      <Text style={{color: "#4ADE80", fontSize: 10}}>
                        {new Date().toLocaleDateString("en-US", {weekday: "short", month: "2-digit", day: "2-digit"})}
                      </Text>
                      <Text style={{color: "#4ADE80", fontSize: 28, fontWeight: "700", marginTop: 2}}>
                        {new Date().toLocaleTimeString("en-US", {hour: "2-digit", minute: "2-digit", hour12: false})}
                      </Text>
                      <View style={{flexDirection: "row", alignItems: "center", gap: 6, marginTop: 4}}>
                        <Text style={{color: "#4ADE80", fontSize: 10}}>No Data Selected</Text>
                      </View>
                    </View>
                    <View style={{
                      width: 140, height: 80,
                      borderWidth: 1, borderColor: "#4ADE8040",
                      borderRadius: 4, justifyContent: "center", alignItems: "center",
                    }}>
                      <Text style={{color: "#4ADE8060", fontSize: 10}}>Dashboard Widget</Text>
                    </View>
                  </View>
                </View>
              ) : (
                <Animated.View style={{alignItems: "center", opacity: isSearching ? pulseAnim : 1}}>
                  <Text style={{color: isSearching ? "#FEF991" : "#555", fontSize: 12}}>
                    {isSearching ? "Connecting to glasses..." : "Glasses not connected"}
                  </Text>
                </Animated.View>
              )}
            </View>
            {/* Distance indicator (reads from depth setting) */}
            <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginTop: 8}}>
              <DistanceIndicator />
            
              <TouchableOpacity onPress={() => push("/miniapps/mirror/mirror")}>
                <Icon name="glasses" size={18} color="#FEF991" />
              </TouchableOpacity>
            </View>
          </View>

          {/* 2-Column Feature Grid */}
          <View style={{flexDirection: "row", flexWrap: "wrap", gap: TILE_GAP}}>
            {/* My G1 - Device tile */}
            <FeatureTile icon="glasses" label="" onPress={() => push("/miniapps/settings/glasses")} height={130}>
              <View>
                <View style={{flexDirection: "row", alignItems: "center", gap: 8}}>
                  <Text style={{color: "#E8E8E8", fontSize: 15, fontWeight: "600"}}>My G1</Text>
                  {glassesConnected && batteryLevel >= 0 && (
                    <View style={{flexDirection: "row", alignItems: "center", gap: 4}}>
                      <Text style={{color: "#999", fontSize: 13}}>{batteryLevel}%</Text>
                      <Icon name={batteryIcon} size={16} color="#999" />
                    </View>
                  )}
                </View>
              </View>
              <View style={{alignItems: "center", paddingVertical: 4}}>
                {getCurrentGlassesImage() && (
                  <Image source={getCurrentGlassesImage()} style={{width: 120, height: 50, resizeMode: "contain"}} />
                )}
              </View>
            </FeatureTile>

            {/* Right column - Brightness + Silent Mode */}
            <View style={{width: TILE_WIDTH, gap: TILE_GAP}}>
              {/* Brightness */}
              <TouchableOpacity
                onPress={() => push("/miniapps/settings/glasses")}
                activeOpacity={0.7}
                style={{
                  height: (130 - TILE_GAP) / 2,
                  backgroundColor: "#2C2C2E",
                  borderRadius: 12,
                  padding: 12,
                  justifyContent: "center",
                  alignItems: "center",
                }}>
                <Icon name="brightness-half" size={22} color="#999" />
              </TouchableOpacity>

              {/* Silent Mode */}
              <TouchableOpacity
                onPress={() => {
                  const newMode = !silentMode
                  setSilentMode(newMode)
                  CoreModule.update("core", {silent_mode: newMode}).catch(() => {})
                }}
                activeOpacity={0.7}
                style={{
                  height: (130 - TILE_GAP) / 2,
                  backgroundColor: silentMode ? "#3A3820" : "#2C2C2E",
                  borderRadius: 12,
                  padding: 12,
                  flexDirection: "row",
                  alignItems: "center",
                  justifyContent: "center",
                  gap: 8,
                }}>
                <Icon name="moon" size={18} color={silentMode ? "#FEF991" : "#999"} />
                <Text style={{color: silentMode ? "#FEF991" : "#999", fontSize: 13}}>Silent Mode</Text>
              </TouchableOpacity>
            </View>

            {/* QuickNote */}
            <FeatureTile icon="file-text" label="QuickNote" onPress={() => {
              push("/miniapps/settings/quicknote-screen")
            }} />

            {/* Translate */}
            <FeatureTile icon="language" label="Translate" onPress={() => {
              push("/miniapps/settings/translate-screen")
            }}>
              <View style={{flexDirection: "row", alignItems: "center", gap: 6}}>
                <Text style={{color: "#999", fontSize: 18}}>A</Text>
                <Icon name="arrow-right" size={14} color="#666" />
                <Text style={{color: "#999", fontSize: 18, fontFamily: Platform.OS === "android" ? "serif" : undefined}}>
                  {"\u05D0"}
                </Text>
              </View>
              <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "500"}}>Translate</Text>
            </FeatureTile>

            {/* Navigate */}
            <FeatureTile icon="map-pin" label="Navigate" onPress={() => push("/miniapps/settings/navigation-config")}>
              <Icon name="locate" size={24} color="#999" />
              <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "500"}}>Navigate</Text>
            </FeatureTile>

            {/* Teleprompt */}
            <FeatureTile icon="align-left" label="Teleprompt" onPress={() => {
              push("/miniapps/settings/teleprompter-screen")
            }}>
              <Icon name="menu" size={24} color="#999" />
              <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "500"}}>Teleprompt</Text>
            </FeatureTile>

            {/* AI Assistant */}
            <FeatureTile icon="world-download" label="AI Assistant" onPress={() => push("/miniapps/settings/ai-chat")} accentColor="#FEF991">
              <View>
                <Icon name="world-download" size={24} color="#FEF991" />
              </View>
              <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "500"}}>AI Assistant</Text>
            </FeatureTile>

            {/* Transcribe */}
            <FeatureTile icon="microphone" label="Transcribe" onPress={() => {
              push("/miniapps/settings/transcribe-screen")
            }}>
              <Icon name="microphone" size={24} color="#999" />
              <Text style={{color: "#E8E8E8", fontSize: 14, fontWeight: "500"}}>Transcribe</Text>
            </FeatureTile>

            {/* Dashboard Config */}
            <FeatureTile icon="layout-dashboard" label="Dashboard" onPress={() => push("/miniapps/settings/dashboard-config")} wide>
              <View style={{flexDirection: "row", alignItems: "center", justifyContent: "space-between"}}>
                <View style={{flexDirection: "row", alignItems: "center", gap: 10}}>
                  <Icon name="layout-dashboard" size={24} color="#FEF991" />
                  <View>
                    <Text style={{color: "#E8E8E8", fontSize: 15, fontWeight: "600"}}>Dashboard Settings</Text>
                    <Text style={{color: "#666", fontSize: 12, marginTop: 2}}>Configure widgets, stocks, weather</Text>
                  </View>
                </View>
                <Icon name="chevron-right" size={20} color="#555" />
              </View>
            </FeatureTile>
          </View>

          {/* More Apps section */}
          <View style={{marginTop: 16}}>
            <AppsGrid />
          </View>
        </View>
      </ScrollView>
    </Screen>
  )
}
