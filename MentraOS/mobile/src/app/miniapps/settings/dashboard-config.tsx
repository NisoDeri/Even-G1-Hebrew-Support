import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, TextInput, Pressable, Platform} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"

const WIDGET_OPTIONS = [
  {id: "weather", label: "Weather", icon: "\u2600\uFE0F"},
  {id: "stocks", label: "Stocks", icon: "\uD83D\uDCC8"},
  {id: "news", label: "News Headlines", icon: "\uD83D\uDCF0"},
  {id: "notes", label: "Quick Notes", icon: "\uD83D\uDCDD"},
]

export default function DashboardConfigScreen() {
  const {theme} = useAppTheme()
  const {goBack} = useNavigationHistory()

  const [dashEnabled, setDashEnabled] = useSetting(SETTINGS.dashboard_enabled.key)
  const [widgets, setWidgets] = useSetting(SETTINGS.dashboard_widgets.key)
  const [stockTickers, setStockTickers] = useSetting(SETTINGS.dashboard_stock_tickers.key)
  const [weatherCity, setWeatherCity] = useSetting(SETTINGS.dashboard_weather_city.key)
  const [weatherLat, setWeatherLat] = useSetting(SETTINGS.dashboard_weather_lat.key)
  const [weatherLon, setWeatherLon] = useSetting(SETTINGS.dashboard_weather_lon.key)
  const [finnhubKey, setFinnhubKey] = useSetting(SETTINGS.dashboard_finnhub_key.key)
  const [refreshSeconds, setRefreshSeconds] = useSetting(SETTINGS.dashboard_refresh_seconds.key)

  const [isActive, setIsActive] = useState(false)
  const [tickerInput, setTickerInput] = useState("")
  const [cityInput, setCityInput] = useState("")

  useEffect(() => {
    checkActiveState()
    setTickerInput(Array.isArray(stockTickers) ? stockTickers.join(", ") : "")
    setCityInput(typeof weatherCity === "string" ? weatherCity : "Tel Aviv")
  }, [])

  const checkActiveState = async () => {
    try {
      const active = await CoreModule.isDashboardActive()
      setIsActive(active)
    } catch {}
  }

  const toggleDashboard = async (value: boolean) => {
    try {
      if (value) {
        await CoreModule.activateDashboard()
      } else {
        await CoreModule.deactivateDashboard()
      }
      setIsActive(value)
      setDashEnabled(value)
      Toast.show({
        type: value ? "success" : "info",
        text1: value ? "Dashboard activated" : "Dashboard deactivated",
      })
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

  const saveFinnhubKey = (key: string) => {
    setFinnhubKey(key)
    CoreModule.setDashboardFinnhubKey(key).catch(() => {})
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
        <Header title="Dashboard Config" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: theme.colors.textDim, textAlign: "center"}}>
            Dashboard requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  const card = {
    backgroundColor: theme.colors.card,
    borderRadius: 12,
    padding: 16,
    borderWidth: 1,
    borderColor: theme.colors.border,
  }

  return (
    <Screen preset="scroll">
      <Header title="Dashboard Config" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{padding: 16, gap: 16}}>
        {/* Main Toggle */}
        <View style={card}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center"}}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={{fontSize: 16, fontWeight: "600", color: theme.colors.text}}>Rich Dashboard</Text>
              <Text style={{fontSize: 13, color: theme.colors.textDim, marginTop: 4}}>
                Replace default display with a two-column dashboard showing time, calendar, weather, stocks, and more
              </Text>
            </View>
            <Switch value={isActive} onValueChange={toggleDashboard} />
          </View>
        </View>

        {/* Widget Selection */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 12}}>
            Right-Side Widgets
          </Text>
          <Text style={{fontSize: 12, color: theme.colors.textDim, marginBottom: 8}}>
            Tap left/right on glasses to cycle between enabled widgets
          </Text>
          {WIDGET_OPTIONS.map((w) => {
            const enabled = Array.isArray(widgets) && widgets.includes(w.id)
            return (
              <Pressable
                key={w.id}
                onPress={() => toggleWidget(w.id)}
                style={{
                  flexDirection: "row",
                  alignItems: "center",
                  justifyContent: "space-between",
                  paddingVertical: 10,
                  borderTopWidth: 1,
                  borderTopColor: theme.colors.border,
                }}>
                <Text style={{fontSize: 14, color: theme.colors.text}}>
                  {w.icon} {w.label}
                </Text>
                <View
                  style={{
                    width: 20,
                    height: 20,
                    borderRadius: 4,
                    borderWidth: 2,
                    borderColor: enabled ? theme.colors.primary : theme.colors.muted_foreground,
                    backgroundColor: enabled ? theme.colors.primary : "transparent",
                    justifyContent: "center",
                    alignItems: "center",
                  }}>
                  {enabled && <Text style={{color: "#fff", fontSize: 12, fontWeight: "bold"}}>{"\u2713"}</Text>}
                </View>
              </Pressable>
            )
          })}
        </View>

        {/* Stock Tickers */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>
            Stock Tickers
          </Text>
          <TextInput
            value={tickerInput}
            onChangeText={setTickerInput}
            placeholder="AAPL, MSFT, TSLA"
            placeholderTextColor={theme.colors.muted_foreground}
            style={{
              borderWidth: 1,
              borderColor: theme.colors.border,
              borderRadius: 8,
              padding: 10,
              fontSize: 14,
              color: theme.colors.text,
            }}
          />
          <Pressable
            onPress={saveStockTickers}
            style={{
              backgroundColor: theme.colors.primary,
              borderRadius: 8,
              padding: 10,
              alignItems: "center",
              marginTop: 8,
            }}>
            <Text style={{color: theme.colors.primary_foreground, fontWeight: "600", fontSize: 14}}>Save Tickers</Text>
          </Pressable>
        </View>

        {/* Finnhub API Key */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 4}}>
            Finnhub API Key (free)
          </Text>
          <Text style={{fontSize: 12, color: theme.colors.textDim, marginBottom: 8}}>
            Get a free key at finnhub.io. Required for stock data.
          </Text>
          <TextInput
            value={typeof finnhubKey === "string" ? finnhubKey : ""}
            onChangeText={(v) => saveFinnhubKey(v)}
            placeholder="Enter Finnhub API key"
            placeholderTextColor={theme.colors.muted_foreground}
            secureTextEntry
            style={{
              borderWidth: 1,
              borderColor: theme.colors.border,
              borderRadius: 8,
              padding: 10,
              fontSize: 14,
              color: theme.colors.text,
            }}
          />
        </View>

        {/* Weather City */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>
            Weather Location
          </Text>
          <TextInput
            value={cityInput}
            onChangeText={setCityInput}
            placeholder="Tel Aviv"
            placeholderTextColor={theme.colors.muted_foreground}
            style={{
              borderWidth: 1,
              borderColor: theme.colors.border,
              borderRadius: 8,
              padding: 10,
              fontSize: 14,
              color: theme.colors.text,
            }}
          />
          <Pressable
            onPress={saveWeatherCity}
            style={{
              backgroundColor: theme.colors.primary,
              borderRadius: 8,
              padding: 10,
              alignItems: "center",
              marginTop: 8,
            }}>
            <Text style={{color: theme.colors.primary_foreground, fontWeight: "600", fontSize: 14}}>
              Save Location
            </Text>
          </Pressable>
          <Text style={{fontSize: 11, color: theme.colors.textDim, marginTop: 4}}>
            Uses Open-Meteo API (free, no key needed). Coordinates default to Tel Aviv.
          </Text>
        </View>

        {/* Refresh Button */}
        <Pressable
          onPress={forceRefresh}
          style={{
            backgroundColor: theme.colors.secondary,
            borderRadius: 12,
            padding: 14,
            alignItems: "center",
          }}>
          <Text style={{color: theme.colors.secondary_foreground, fontWeight: "600", fontSize: 15}}>
            Force Dashboard Refresh
          </Text>
        </Pressable>

        {/* Instructions */}
        <View style={{padding: 4}}>
          <Text style={{fontSize: 12, color: theme.colors.textDim, lineHeight: 18}}>
            <Text style={{fontWeight: "600"}}>On the glasses:</Text>
            {"\n"}{"\u2022"} Head up = show/refresh dashboard
            {"\n"}{"\u2022"} Right tap = next widget
            {"\n"}{"\u2022"} Left tap = previous widget
            {"\n"}{"\u2022"} Double tap = exit dashboard view
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
