import {Platform, View, Image, ScrollView, TouchableOpacity} from "react-native"

import {Icon, Screen, Text} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"
import {useGlassesStore} from "@/stores/glasses"
import {DeviceTypes} from "@/../../cloud/packages/types/src"
import {
  getEvenRealitiesG1Image,
  getGlassesImage,
} from "@/utils/getGlassesImage"
import CoreModule from "core"
import {VersionInfo} from "@/components/dev/VersionInfo"
import {showAlert} from "@/utils/AlertUtils"
import {useRef} from "react"
import {MiniAppDualButtonHeader} from "@/components/miniapps/DualButton"

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

function SettingsRow({label, value, onPress, icon, showChevron = true, destructive = false}: {
  label: string
  value?: string
  onPress?: () => void
  icon?: string
  showChevron?: boolean
  destructive?: boolean
}) {
  const {theme} = useAppTheme()
  return (
    <TouchableOpacity
      onPress={onPress}
      disabled={!onPress}
      activeOpacity={0.6}
      style={{
        flexDirection: "row",
        justifyContent: "space-between",
        alignItems: "center",
        paddingVertical: 16,
        paddingHorizontal: 16,
        borderBottomWidth: 0.5,
        borderBottomColor: "#333",
      }}>
      <View style={{flexDirection: "row", alignItems: "center", gap: 12}}>
        {icon && <Icon name={icon as any} size={20} color={destructive ? "#FF6B6B" : "#888"} />}
        <Text style={{color: destructive ? "#FF6B6B" : "#E8E8E8", fontSize: 15}}>{label}</Text>
      </View>
      <View style={{flexDirection: "row", alignItems: "center", gap: 8}}>
        {value && <Text style={{color: "#888", fontSize: 14}}>{value}</Text>}
        {showChevron && <Icon name="chevron-right" size={18} color="#555" />}
      </View>
    </TouchableOpacity>
  )
}

export default function AccountPage() {
  const {theme} = useAppTheme()
  const {push} = useNavigationHistory()
  const [devMode] = useSetting(SETTINGS.dev_mode.key)
  const [superMode] = useSetting(SETTINGS.super_mode.key)
  const [defaultWearable] = useSetting(SETTINGS.default_wearable.key)
  const viewShotRef = useRef<View>(null)

  const glassesConnected = useGlassesStore((state) => state.connected)
  const batteryLevel = useGlassesStore((state) => state.batteryLevel)
  const charging = useGlassesStore((state) => state.charging)
  const glassesStyle = useGlassesStore((state) => state.style)
  const color = useGlassesStore((state) => state.color)

  const getCurrentGlassesImage = () => {
    if (!defaultWearable) return null
    if (defaultWearable === DeviceTypes.G1) {
      return getEvenRealitiesG1Image(glassesStyle, color, "folded", "l", true, -1)
    }
    return getGlassesImage(defaultWearable)
  }

  const handleDisconnect = () => {
    showAlert("Disconnect", "Are you sure you want to disconnect from your glasses?", [
      {text: "Cancel", style: "cancel"},
      {
        text: "Disconnect",
        style: "destructive",
        onPress: () => CoreModule.disconnect(),
      },
    ])
  }

  const handleQuickRestart = async () => {
    try {
      await CoreModule.disconnect()
      setTimeout(() => CoreModule.connectDefault(), 2000)
    } catch {}
  }

  return (
    <Screen preset="fixed" safeAreaEdges={["top"]} ref={viewShotRef} className="px-0">
      <MiniAppDualButtonHeader packageName="com.mentra.settings" viewShotRef={viewShotRef} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* Device Hero Section */}
        {defaultWearable && (
          <View style={{alignItems: "center", paddingVertical: 20}}>
            <Text style={{fontSize: 18, fontWeight: "600", color: "#FFF", marginBottom: 4}}>My Even G1</Text>
            {glassesConnected && batteryLevel >= 0 && (
              <View style={{flexDirection: "row", alignItems: "center", gap: 6, marginTop: 4}}>
                <Text style={{color: "#999", fontSize: 14, fontFamily: "monospace"}}>
                  {batteryLevel}%
                </Text>
                <Icon
                  name={charging ? "battery-charging" : batteryLevel >= 50 ? "battery-2" : "battery-1"}
                  size={18}
                  color="#999"
                />
              </View>
            )}
            {getCurrentGlassesImage() && (
              <Image
                source={getCurrentGlassesImage()}
                style={{width: 220, height: 100, resizeMode: "contain", marginTop: 12}}
              />
            )}
          </View>
        )}

        {/* Basic Info */}
        <SectionHeader title="Basic Info" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <SettingsRow
            icon="glasses"
            label="Device Info"
            onPress={() => push("/miniapps/settings/device-info")}
          />
          <SettingsRow
            icon="bell"
            label="Notifications"
            onPress={() => push("/miniapps/settings/notifications")}
          />
          {Platform.OS === "android" && (
            <SettingsRow
              icon="layout-dashboard"
              label="Dashboard"
              onPress={() => push("/miniapps/settings/dashboard-config")}
            />
          )}
          {Platform.OS === "android" && (
            <SettingsRow
              icon="world-download"
              label="AI Assistant"
              onPress={() => push("/miniapps/settings/ai-config")}
            />
          )}
          {Platform.OS === "android" && (
            <SettingsRow
              icon="locate"
              label="Navigation"
              onPress={() => push("/miniapps/settings/navigation-config")}
            />
          )}
        </View>

        {/* Display & Control */}
        <SectionHeader title="Display & Control" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <SettingsRow
            icon="layout-bottom"
            label="HeadUp Control"
            value="Dashboard"
            onPress={() => push("/miniapps/settings/dashboard")}
          />
          <SettingsRow
            icon="hand-finger"
            label="TouchBar Control"
            onPress={() => push("/miniapps/settings/touchbar-control")}
          />
          <SettingsRow
            icon="volume"
            label="Voice Control"
            onPress={() => push("/miniapps/settings/voice-control")}
          />
          <SettingsRow
            icon="arrows-move-vertical"
            label="Display Position"
            onPress={() => push("/miniapps/settings/position")}
          />
          {Platform.OS === "android" && (
            <SettingsRow
              icon="aleph"
              label="Hebrew on Glasses"
              onPress={() => push("/miniapps/settings/hebrew-glasses")}
            />
          )}
        </View>

        {/* App Settings */}
        <SectionHeader title="App Settings" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          {superMode && (
            <SettingsRow
              icon="sun"
              label="Appearance"
              onPress={() => push("/miniapps/settings/appearance")}
            />
          )}
          <SettingsRow
            icon="microphone"
            label="Microphone"
            onPress={() => push("/miniapps/settings/microphone")}
          />
          <SettingsRow
            icon="file-type-2"
            label="Transcription"
            onPress={() => push("/miniapps/settings/transcription")}
          />
          <SettingsRow
            icon="shield-lock"
            label="Privacy"
            onPress={() => push("/miniapps/settings/privacy")}
          />
          <SettingsRow
            icon="circle-user"
            label="Profile"
            onPress={() => push("/miniapps/settings/profile")}
          />
        </View>

        {/* Advanced */}
        {devMode && (
          <>
            <SectionHeader title="Advanced" />
            <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
              <SettingsRow
                icon="user-code"
                label="Developer Settings"
                onPress={() => push("/miniapps/settings/developer")}
              />
            </View>
          </>
        )}

        {/* Quick Actions */}
        <View style={{marginTop: 24, gap: 10}}>
          <TouchableOpacity
            onPress={handleQuickRestart}
            style={{
              backgroundColor: "#2C2C2E",
              borderRadius: 12,
              padding: 16,
              alignItems: "center",
            }}>
            <Text style={{color: "#E8E8E8", fontSize: 15, fontWeight: "500"}}>Quick Restart</Text>
          </TouchableOpacity>

          <TouchableOpacity
            onPress={handleDisconnect}
            style={{
              backgroundColor: "#2C2C2E",
              borderRadius: 12,
              padding: 16,
              alignItems: "center",
            }}>
            <Text style={{color: "#FF6B6B", fontSize: 15, fontWeight: "500"}}>Disconnect</Text>
          </TouchableOpacity>
        </View>

        <View style={{marginTop: 20}}>
          <VersionInfo />
        </View>
      </ScrollView>
    </Screen>
  )
}
