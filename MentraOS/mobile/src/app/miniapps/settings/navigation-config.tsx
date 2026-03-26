import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, Platform, TouchableOpacity, Dimensions} from "react-native"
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
  const [travelMode, setTravelMode] = useState<"walking" | "cycling">("walking")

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

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* Search / Destination Input */}
        <View style={{marginTop: 12}}>
          <View style={{
            backgroundColor: "#2C2C2E",
            borderRadius: 12,
            overflow: "hidden",
          }}>
            <View style={{
              flexDirection: "row", alignItems: "center", gap: 10,
              paddingHorizontal: 14, paddingVertical: 14,
              borderBottomWidth: 0.5, borderBottomColor: "#333",
            }}>
              <View style={{
                width: 8, height: 8, borderRadius: 4,
                borderWidth: 2, borderColor: "#FEF991",
              }} />
              <Text style={{color: "#888", fontSize: 14, flex: 1}}>Your location</Text>
            </View>
            <View style={{
              flexDirection: "row", alignItems: "center", gap: 10,
              paddingHorizontal: 14, paddingVertical: 14,
            }}>
              <View style={{
                width: 8, height: 8, borderRadius: 4,
                backgroundColor: "#FF4444",
              }} />
              <Text style={{color: "#888", fontSize: 14, flex: 1}}>Choose destination</Text>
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
              Start navigation to see map here
            </Text>
          </View>
        </View>

        {/* Travel Mode */}
        <View style={{flexDirection: "row", gap: 8, marginTop: 12}}>
          <TouchableOpacity
            onPress={() => setTravelMode("walking")}
            style={{
              flex: 1,
              backgroundColor: travelMode === "walking" ? "#3A3820" : "#2C2C2E",
              borderRadius: 12,
              paddingVertical: 14,
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "center",
              gap: 8,
            }}>
            <Icon name="walk" size={18} color={travelMode === "walking" ? "#FEF991" : "#888"} />
            <View>
              <Text style={{
                color: travelMode === "walking" ? "#FEF991" : "#E8E8E8",
                fontSize: 14, fontWeight: "600",
              }}>Walking</Text>
            </View>
          </TouchableOpacity>

          <TouchableOpacity
            onPress={() => setTravelMode("cycling")}
            style={{
              flex: 1,
              backgroundColor: travelMode === "cycling" ? "#3A3820" : "#2C2C2E",
              borderRadius: 12,
              paddingVertical: 14,
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "center",
              gap: 8,
            }}>
            <Icon name="bike" size={18} color={travelMode === "cycling" ? "#FEF991" : "#888"} />
            <View>
              <Text style={{
                color: travelMode === "cycling" ? "#FEF991" : "#E8E8E8",
                fontSize: 14, fontWeight: "600",
              }}>Cycling</Text>
            </View>
          </TouchableOpacity>
        </View>

        {/* Start Button */}
        <TouchableOpacity
          style={{
            backgroundColor: "#2C2C2E",
            borderRadius: 12,
            padding: 16,
            alignItems: "center",
            marginTop: 12,
            flexDirection: "row",
            justifyContent: "center",
            gap: 8,
          }}>
          <Icon name="arrow-right" size={18} color="#E8E8E8" />
          <Text style={{color: "#E8E8E8", fontSize: 16, fontWeight: "500"}}>Start</Text>
        </TouchableOpacity>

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

        {/* Supported Apps */}
        <SectionHeader title="Supported Apps" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{
            flexDirection: "row", alignItems: "center", gap: 12,
            paddingVertical: 14, paddingHorizontal: 16,
            borderBottomWidth: 0.5, borderBottomColor: "#333",
          }}>
            <Icon name="map-pin" size={20} color="#4ADE80" />
            <Text style={{color: "#E8E8E8", fontSize: 15}}>Google Maps</Text>
          </View>
          <View style={{
            flexDirection: "row", alignItems: "center", gap: 12,
            paddingVertical: 14, paddingHorizontal: 16,
          }}>
            <Icon name="map-pin" size={20} color="#3B82F6" />
            <Text style={{color: "#E8E8E8", fontSize: 15}}>Waze</Text>
          </View>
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
