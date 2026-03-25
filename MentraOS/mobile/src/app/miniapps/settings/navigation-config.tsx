import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, Platform} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"

export default function NavigationConfigScreen() {
  const {theme} = useAppTheme()
  const {goBack} = useNavigationHistory()

  const [navEnabled, setNavEnabled] = useSetting(SETTINGS.navigation_enabled.key)
  const [isActive, setIsActive] = useState(false)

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
      if (value) {
        await CoreModule.activateNavigation()
      } else {
        await CoreModule.deactivateNavigation()
      }
      setIsActive(value)
      setNavEnabled(value)
      Toast.show({
        type: value ? "success" : "info",
        text1: value ? "Navigation activated" : "Navigation deactivated",
      })
    } catch {
      Toast.show({type: "error", text1: "Failed to toggle navigation"})
    }
  }

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Navigation" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: theme.colors.textDim, textAlign: "center"}}>
            Navigation requires Android with Even Realities G1 glasses.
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
      <Header title="Navigation" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{padding: 16, gap: 16}}>
        {/* Main Toggle */}
        <View style={card}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center"}}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={{fontSize: 16, fontWeight: "600", color: theme.colors.text}}>
                Navigation on Glasses
              </Text>
              <Text style={{fontSize: 13, color: theme.colors.textDim, marginTop: 4}}>
                Display turn-by-turn directions and map sketch on the G1 glasses when navigating with Google Maps or
                Waze.
              </Text>
            </View>
            <Switch value={isActive} onValueChange={toggleNav} />
          </View>
        </View>

        {/* How it works */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>How It Works</Text>
          <Text style={{fontSize: 13, color: theme.colors.textDim, lineHeight: 20}}>
            1. Start navigation in Google Maps or Waze on your phone{"\n"}
            2. The glasses will automatically display turn-by-turn instructions with a map sketch{"\n"}
            3. Look up to see a wider map overview{"\n"}
            4. Look back down to return to turn-by-turn view
          </Text>
        </View>

        {/* Supported Apps */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>
            Supported Navigation Apps
          </Text>
          <Text style={{fontSize: 13, color: theme.colors.text}}>
            {"\u2022"} Google Maps{"\n"}
            {"\u2022"} Waze
          </Text>
        </View>

        {/* Display Modes */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>Display Modes</Text>
          <Text style={{fontSize: 13, color: theme.colors.textDim, lineHeight: 20}}>
            <Text style={{fontWeight: "600"}}>Turn-by-turn (default):</Text>
            {"\n"}Left side: street name, direction arrow, distance, ETA
            {"\n"}Right side: map sketch with route and your position
            {"\n\n"}
            <Text style={{fontWeight: "600"}}>Map overview (head-up):</Text>
            {"\n"}Wider map view with full route visible
          </Text>
        </View>

        {/* Hebrew Street Names */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>
            Hebrew Street Names
          </Text>
          <Text style={{fontSize: 13, color: theme.colors.textDim}}>
            Street names in Hebrew are fully supported through our bitmap rendering pipeline. The same StaticLayout
            engine that handles Hebrew notifications handles Hebrew street names.
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
