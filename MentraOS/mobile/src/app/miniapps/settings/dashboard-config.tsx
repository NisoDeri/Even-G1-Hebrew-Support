import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, TextInput, Pressable, Platform, TouchableOpacity} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"

const DISPLAY_MODES = [
  {id: "full", label: "Full"},
  {id: "dual", label: "Dual"},
  {id: "minimal", label: "Minimal"},
]

const WIDGET_OPTIONS = [
  {id: "quicknote", label: "QuickNote", icon: "file-text"},
  {id: "stocks", label: "Stocks", icon: "trending-up"},
  {id: "news", label: "News", icon: "news"},
  {id: "weather", label: "Map", icon: "map-pin"},
]

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

function SettingsRow({label, value, onPress, showChevron = true}: {
  label: string
  value?: string
  onPress?: () => void
  showChevron?: boolean
}) {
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
      <Text style={{color: "#E8E8E8", fontSize: 15}}>{label}</Text>
      <View style={{flexDirection: "row", alignItems: "center", gap: 8}}>
        {value && <Text style={{color: "#888", fontSize: 14}}>{value}</Text>}
        {showChevron && <Icon name="chevron-right" size={18} color="#555" />}
      </View>
    </TouchableOpacity>
  )
}

export default function DashboardConfigScreen() {
  const {theme} = useAppTheme()
  const {goBack} = useNavigationHistory()

  const [dashEnabled, setDashEnabled] = useSetting(SETTINGS.dashboard_enabled.key)
  const [widgets, setWidgets] = useSetting(SETTINGS.dashboard_widgets.key)
  const [stockTickers, setStockTickers] = useSetting(SETTINGS.dashboard_stock_tickers.key)
  const [weatherCity, setWeatherCity] = useSetting(SETTINGS.dashboard_weather_city.key)
  const [finnhubKey, setFinnhubKey] = useSetting(SETTINGS.dashboard_finnhub_key.key)
  const [refreshSeconds, setRefreshSeconds] = useSetting(SETTINGS.dashboard_refresh_seconds.key)

  const [isActive, setIsActive] = useState(false)
  const [displayMode, setDisplayMode] = useState("full")
  const [tickerInput, setTickerInput] = useState("")
  const [cityInput, setCityInput] = useState("")

  useEffect(() => {
    checkActiveState()
    setTickerInput(Array.isArray(stockTickers) ? stockTickers.join(", ") : "")
    setCityInput(typeof weatherCity === "string" ? weatherCity : "Kiryat Ata")
  }, [])

  const checkActiveState = async () => {
    try {
      const active = await CoreModule.isDashboardActive()
      setIsActive(active)
    } catch {}
  }

  const toggleDashboard = async (value: boolean) => {
    try {
      if (value) await CoreModule.activateDashboard()
      else await CoreModule.deactivateDashboard()
      setIsActive(value)
      setDashEnabled(value)
      Toast.show({type: value ? "success" : "info", text1: value ? "Dashboard activated" : "Dashboard deactivated"})
    } catch {
      Toast.show({type: "error", text1: "Failed to toggle dashboard"})
    }
  }

  const toggleWidget = (widgetId: string) => {
    const current: string[] = Array.isArray(widgets) ? widgets : ["weather", "stocks", "news"]
    let updated: string[]
    if (current.includes(widgetId)) {
      updated = current.filter((w: string) => w !== widgetId)
    } else {
      updated = [...current, widgetId]
    }
    setWidgets(updated)
    CoreModule.configureDashboardWidgets(updated).catch(() => {})
  }

  const saveStockTickers = () => {
    const tickers = tickerInput
      .split(",")
      .map((t: string) => t.trim().toUpperCase())
      .filter((t: string) => t.length > 0)
    setStockTickers(tickers)
    CoreModule.configureDashboardStocks(tickers).catch(() => {})
    Toast.show({type: "success", text1: `${tickers.length} tickers saved`})
  }

  const saveWeatherCity = () => {
    setWeatherCity(cityInput)
    Toast.show({type: "success", text1: `Weather city set to ${cityInput}`})
  }

  const forceRefresh = async () => {
    try {
      await CoreModule.refreshDashboard()
      Toast.show({type: "success", text1: "Dashboard refreshed"})
    } catch {
      Toast.show({type: "error", text1: "Failed to refresh"})
    }
  }

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Dashboard" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: "#888", textAlign: "center"}}>
            Dashboard requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  const activeWidgets: string[] = Array.isArray(widgets) ? widgets : ["weather", "stocks", "news"]

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Dashboard" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* Layout Preview */}
        <View style={{
          backgroundColor: "#000",
          borderRadius: 12,
          padding: 16,
          marginTop: 8,
        }}>
          <View style={{
            borderWidth: 1, borderColor: "#333", borderRadius: 8, padding: 12,
            flexDirection: "row", justifyContent: "space-between", minHeight: 80,
          }}>
            <View style={{flex: 0.45}}>
              <View style={{
                backgroundColor: "#222", borderRadius: 4, padding: 6, marginBottom: 4,
              }}>
                <Text style={{color: "#4ADE80", fontSize: 9}}>Status</Text>
              </View>
              <View style={{
                backgroundColor: "#222", borderRadius: 4, padding: 6,
              }}>
                <Text style={{color: "#4ADE80", fontSize: 9}}>Calendar</Text>
              </View>
            </View>
            <View style={{flex: 0.5, justifyContent: "center", alignItems: "center"}}>
              <View style={{
                backgroundColor: "#222", borderRadius: 4, padding: 8, width: "100%", alignItems: "center",
              }}>
                <Text style={{color: "#4ADE80", fontSize: 9}}>Widget</Text>
                <Icon name="file-text" size={16} color="#4ADE8060" />
              </View>
            </View>
          </View>
        </View>

        {/* Display Mode */}
        <SectionHeader title="Display Mode" />
        <View style={{
          flexDirection: "row",
          backgroundColor: "#2C2C2E",
          borderRadius: 12,
          overflow: "hidden",
        }}>
          {DISPLAY_MODES.map((mode) => (
            <TouchableOpacity
              key={mode.id}
              onPress={() => setDisplayMode(mode.id)}
              style={{
                flex: 1,
                paddingVertical: 12,
                alignItems: "center",
                backgroundColor: displayMode === mode.id ? "#3A3820" : "transparent",
                borderRadius: displayMode === mode.id ? 10 : 0,
              }}>
              <Text style={{
                color: displayMode === mode.id ? "#FEF991" : "#888",
                fontSize: 14,
                fontWeight: displayMode === mode.id ? "600" : "400",
              }}>
                {mode.label}
              </Text>
            </TouchableOpacity>
          ))}
        </View>

        {/* Widget Selection */}
        <SectionHeader title="Widget Selection" />
        <View style={{flexDirection: "row", flexWrap: "wrap", gap: 8}}>
          {WIDGET_OPTIONS.map((w) => {
            const enabled = activeWidgets.includes(w.id)
            return (
              <TouchableOpacity
                key={w.id}
                onPress={() => toggleWidget(w.id)}
                style={{
                  width: (SCREEN_WIDTH - 32 - 16) / 3,
                  backgroundColor: enabled ? "#3A3820" : "#2C2C2E",
                  borderRadius: 12,
                  padding: 14,
                  alignItems: "center",
                  gap: 8,
                }}>
                <Icon name={w.icon as any} size={22} color={enabled ? "#FEF991" : "#888"} />
                <Text style={{
                  color: enabled ? "#FEF991" : "#888",
                  fontSize: 12,
                  fontWeight: enabled ? "600" : "400",
                }}>
                  {w.label}
                </Text>
              </TouchableOpacity>
            )
          })}
        </View>

        {/* Widget Settings */}
        <SectionHeader title="Widget Settings" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <SettingsRow label="Calendar" onPress={() => {}} />
          <SettingsRow label="Stocks" onPress={() => {}} />
          <SettingsRow label="News" onPress={() => {}} />
          <SettingsRow label="Weather" onPress={() => {}} showChevron={true} />
        </View>

        {/* Status Settings */}
        <SectionHeader title="Status Settings" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <SettingsRow label="Time Format" value="24-Hour Time" />
          <SettingsRow label="Temp Unit" value="Celsius" showChevron={true} />
        </View>

        {/* Stock Tickers Input */}
        <SectionHeader title="Stock Tickers" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <TextInput
            value={tickerInput}
            onChangeText={setTickerInput}
            placeholder="GOOGL, NVDA, AAPL"
            placeholderTextColor="#555"
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 12,
              fontSize: 14,
              color: "#E8E8E8",
            }}
          />
          <TouchableOpacity
            onPress={saveStockTickers}
            style={{
              backgroundColor: "#3A3820",
              borderRadius: 8,
              padding: 12,
              alignItems: "center",
              marginTop: 10,
            }}>
            <Text style={{color: "#FEF991", fontWeight: "600", fontSize: 14}}>Save Tickers</Text>
          </TouchableOpacity>
        </View>

        {/* Weather Location */}
        <SectionHeader title="Weather Location" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <TextInput
            value={cityInput}
            onChangeText={setCityInput}
            placeholder="Kiryat Ata"
            placeholderTextColor="#555"
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 12,
              fontSize: 14,
              color: "#E8E8E8",
            }}
          />
          <TouchableOpacity
            onPress={saveWeatherCity}
            style={{
              backgroundColor: "#3A3820",
              borderRadius: 8,
              padding: 12,
              alignItems: "center",
              marginTop: 10,
            }}>
            <Text style={{color: "#FEF991", fontWeight: "600", fontSize: 14}}>Save Location</Text>
          </TouchableOpacity>
          <Text style={{fontSize: 11, color: "#666", marginTop: 6}}>
            Uses Open-Meteo API (free, no key needed)
          </Text>
        </View>

        {/* Finnhub Key */}
        <SectionHeader title="Finnhub API Key" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <TextInput
            value={typeof finnhubKey === "string" ? finnhubKey : ""}
            onChangeText={(v) => {
              setFinnhubKey(v)
              CoreModule.setDashboardFinnhubKey(v).catch(() => {})
            }}
            placeholder="Enter Finnhub API key"
            placeholderTextColor="#555"
            secureTextEntry
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 12,
              fontSize: 14,
              color: "#E8E8E8",
            }}
          />
          <Text style={{fontSize: 11, color: "#666", marginTop: 6}}>
            Free key at finnhub.io -- required for stock data
          </Text>
        </View>

        {/* Dashboard Toggle + Refresh */}
        <SectionHeader title="Dashboard Control" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{
            flexDirection: "row", justifyContent: "space-between", alignItems: "center",
            paddingVertical: 14, paddingHorizontal: 16,
            borderBottomWidth: 0.5, borderBottomColor: "#333",
          }}>
            <Text style={{color: "#E8E8E8", fontSize: 15}}>Rich Dashboard</Text>
            <Switch value={isActive} onValueChange={toggleDashboard} />
          </View>
        </View>

        <TouchableOpacity
          onPress={forceRefresh}
          style={{
            backgroundColor: "#2C2C2E",
            borderRadius: 12,
            padding: 14,
            alignItems: "center",
            marginTop: 10,
          }}>
          <Text style={{color: "#E8E8E8", fontWeight: "500", fontSize: 15}}>Force Refresh</Text>
        </TouchableOpacity>

        {/* Instructions */}
        <View style={{padding: 8, marginTop: 12}}>
          <Text style={{fontSize: 12, color: "#666", lineHeight: 20}}>
            <Text style={{fontWeight: "600", color: "#888"}}>On the glasses:</Text>
            {"\n"}Head up = show/refresh dashboard
            {"\n"}Right tap = next widget
            {"\n"}Left tap = previous widget
            {"\n"}Double tap = exit dashboard
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}

const SCREEN_WIDTH = require("react-native").Dimensions.get("window").width
