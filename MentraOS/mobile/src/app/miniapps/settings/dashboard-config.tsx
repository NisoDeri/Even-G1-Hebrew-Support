import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, TextInput, Platform, TouchableOpacity} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"

const WIDGET_OPTIONS = [
  {id: "health", label: "Health", icon: "heart"},
  {id: "quicknote", label: "Notes", icon: "file-text"},
  {id: "stocks", label: "Stocks", icon: "trending-up"},
  {id: "news", label: "News", icon: "news"},
]

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

export default function DashboardConfigScreen() {
  const {goBack} = useNavigationHistory()

  const [dashEnabled, setDashEnabled] = useSetting(SETTINGS.dashboard_enabled.key)
  const [widgets, setWidgets] = useSetting(SETTINGS.dashboard_widgets.key)
  const [stockTickers, setStockTickers] = useSetting(SETTINGS.dashboard_stock_tickers.key)
  const [weatherCity, setWeatherCity] = useSetting(SETTINGS.dashboard_weather_city.key)

  const [isActive, setIsActive] = useState(false)
  const [autoCycle, setAutoCycle] = useState(true)
  const [tickerInput, setTickerInput] = useState("")
  const [cityInput, setCityInput] = useState("")
  const [expandedWidget, setExpandedWidget] = useState<string | null>(null)
  const [stepGoal, setStepGoal] = useSetting("health_step_goal")
  const [stepGoalInput, setStepGoalInput] = useState("")

  useEffect(() => {
    checkActiveState()
    setTickerInput(Array.isArray(stockTickers) ? stockTickers.join(", ") : "")
    setCityInput(typeof weatherCity === "string" ? weatherCity : "Kiryat Ata")
    setStepGoalInput(typeof stepGoal === "number" ? String(stepGoal) : "10000")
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

  const toggleAutoCycle = async (value: boolean) => {
    try {
      setAutoCycle(value)
      await CoreModule.setDashboardAutoCycle(value)
    } catch {
      Toast.show({type: "error", text1: "Failed to set auto-cycle"})
    }
  }

  const activeWidgets: string[] = Array.isArray(widgets) ? widgets : ["health", "stocks", "news"]

  const toggleWidget = (widgetId: string) => {
    let updated: string[]
    if (activeWidgets.includes(widgetId)) {
      updated = activeWidgets.filter((w: string) => w !== widgetId)
    } else {
      updated = [...activeWidgets, widgetId]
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
    CoreModule.refreshDashboard().catch(() => {})
    Toast.show({type: "success", text1: `${tickers.length} tickers saved`})
  }

  const saveWeatherCity = () => {
    setWeatherCity(cityInput)
    CoreModule.configureDashboardWeather(32.8093, 35.1063, cityInput).catch(() => {})
    CoreModule.refreshDashboard().catch(() => {})
    Toast.show({type: "success", text1: `Weather set to ${cityInput}`})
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

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Dashboard" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* Dashboard Control */}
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
          <View style={{
            flexDirection: "row", justifyContent: "space-between", alignItems: "center",
            paddingVertical: 14, paddingHorizontal: 16,
          }}>
            <View>
              <Text style={{color: "#E8E8E8", fontSize: 15}}>Auto-Cycle Widgets</Text>
              <Text style={{color: "#666", fontSize: 11, marginTop: 2}}>15s per widget, 30s for news</Text>
            </View>
            <Switch value={autoCycle} onValueChange={toggleAutoCycle} />
          </View>
        </View>

        {/* Widget Selection + Inline Settings */}
        <SectionHeader title="Right-Side Widgets" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          {WIDGET_OPTIONS.map((w, idx) => {
            const enabled = activeWidgets.includes(w.id)
            const isExpanded = expandedWidget === w.id
            const hasSettings = w.id === "stocks" || w.id === "news" || w.id === "health"
            const isLast = idx === WIDGET_OPTIONS.length - 1

            return (
              <View key={w.id}>
                <View style={{
                  flexDirection: "row", alignItems: "center",
                  paddingVertical: 14, paddingHorizontal: 16,
                  borderBottomWidth: (isLast && !isExpanded) ? 0 : 0.5,
                  borderBottomColor: "#333",
                }}>
                  <TouchableOpacity
                    onPress={() => toggleWidget(w.id)}
                    style={{flexDirection: "row", alignItems: "center", flex: 1, gap: 12}}
                  >
                    <Icon name={w.icon as any} size={20} color={enabled ? "#FEF991" : "#666"} />
                    <Text style={{color: enabled ? "#E8E8E8" : "#888", fontSize: 15, fontWeight: enabled ? "500" : "400"}}>
                      {w.label}
                    </Text>
                  </TouchableOpacity>
                  <View style={{flexDirection: "row", alignItems: "center", gap: 12}}>
                    <Switch value={enabled} onValueChange={() => toggleWidget(w.id)} />
                    {hasSettings && (
                      <TouchableOpacity onPress={() => setExpandedWidget(isExpanded ? null : w.id)}>
                        <Icon name={isExpanded ? "chevron-up" : "chevron-down"} size={18} color="#555" />
                      </TouchableOpacity>
                    )}
                  </View>
                </View>

                {/* Expanded settings for Stocks */}
                {isExpanded && w.id === "stocks" && (
                  <View style={{paddingHorizontal: 16, paddingBottom: 14, backgroundColor: "#252527"}}>
                    <Text style={{color: "#888", fontSize: 12, marginBottom: 8}}>Stock Tickers</Text>
                    <TextInput
                      value={tickerInput}
                      onChangeText={setTickerInput}
                      placeholder="GOOGL, NVDA, AAPL"
                      placeholderTextColor="#555"
                      style={{
                        backgroundColor: "#1C1C1E", borderRadius: 8, padding: 10,
                        fontSize: 14, color: "#E8E8E8",
                      }}
                    />
                    <TouchableOpacity
                      onPress={saveStockTickers}
                      style={{
                        backgroundColor: "#3A3820", borderRadius: 8, padding: 10,
                        alignItems: "center", marginTop: 8,
                      }}>
                      <Text style={{color: "#FEF991", fontWeight: "600", fontSize: 13}}>Save Tickers</Text>
                    </TouchableOpacity>
                  </View>
                )}

                {/* Expanded settings for News */}
                {isExpanded && w.id === "news" && (
                  <View style={{paddingHorizontal: 16, paddingBottom: 14, backgroundColor: "#252527"}}>
                    <Text style={{color: "#888", fontSize: 12}}>
                      News feeds from RSS. Left tap on glasses scrolls through headlines.
                    </Text>
                  </View>
                )}

                {/* Expanded settings for Health */}
                {isExpanded && w.id === "health" && (
                  <View style={{paddingHorizontal: 16, paddingBottom: 14, backgroundColor: "#252527"}}>
                    <Text style={{color: "#888", fontSize: 12, marginBottom: 8}}>Daily Step Goal</Text>
                    <TextInput
                      value={stepGoalInput}
                      onChangeText={setStepGoalInput}
                      keyboardType="numeric"
                      placeholder="10000"
                      placeholderTextColor="#555"
                      style={{
                        backgroundColor: "#1C1C1E", borderRadius: 8, padding: 10,
                        fontSize: 14, color: "#E8E8E8",
                      }}
                    />
                    <TouchableOpacity
                      onPress={() => {
                        const val = parseInt(stepGoalInput, 10) || 10000
                        setStepGoal(val)
                        CoreModule.refreshDashboard().catch(() => {})
                        Toast.show({type: "success", text1: `Step goal set to ${val.toLocaleString()}`})
                      }}
                      style={{
                        backgroundColor: "#3A3820", borderRadius: 8, padding: 10,
                        alignItems: "center", marginTop: 8,
                      }}>
                      <Text style={{color: "#FEF991", fontWeight: "600", fontSize: 13}}>Save Goal</Text>
                    </TouchableOpacity>
                  </View>
                )}
              </View>
            )
          })}
        </View>

        {/* Weather Location (always on left side) */}
        <SectionHeader title="Weather (Left Side)" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <Text style={{color: "#888", fontSize: 12, marginBottom: 8}}>City Name</Text>
          <TextInput
            value={cityInput}
            onChangeText={setCityInput}
            placeholder="Kiryat Ata"
            placeholderTextColor="#555"
            style={{
              backgroundColor: "#1C1C1E", borderRadius: 8, padding: 10,
              fontSize: 14, color: "#E8E8E8",
            }}
          />
          <TouchableOpacity
            onPress={saveWeatherCity}
            style={{
              backgroundColor: "#3A3820", borderRadius: 8, padding: 10,
              alignItems: "center", marginTop: 8,
            }}>
            <Text style={{color: "#FEF991", fontWeight: "600", fontSize: 13}}>Save Location</Text>
          </TouchableOpacity>
          <Text style={{fontSize: 11, color: "#555", marginTop: 6}}>
            Icon + temperature always displayed next to date.
          </Text>
        </View>

        <TouchableOpacity
          onPress={forceRefresh}
          style={{
            backgroundColor: "#2C2C2E", borderRadius: 12, padding: 14,
            alignItems: "center", marginTop: 16,
          }}>
          <Text style={{color: "#E8E8E8", fontWeight: "500", fontSize: 15}}>Force Refresh</Text>
        </TouchableOpacity>

        {/* Instructions */}
        <View style={{padding: 8, marginTop: 12}}>
          <Text style={{fontSize: 12, color: "#666", lineHeight: 20}}>
            <Text style={{fontWeight: "600", color: "#888"}}>On the glasses:</Text>
            {"\n"}Head up = show dashboard
            {"\n"}Head down = dismiss dashboard
            {"\n"}Right tap = next widget
            {"\n"}Left tap = prev widget (next item in News)
            {"\n"}Double tap = dismiss dashboard
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
