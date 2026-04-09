import {ScrollView, View, TouchableOpacity} from "react-native"

import {Header, Screen, Text, Icon} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useGlassesStore} from "@/stores/glasses"
import {SETTINGS, useSetting} from "@/stores/settings"
import CoreModule from "core"
import {showAlert} from "@/utils/AlertUtils"

function InfoRow({label, value, onPress, showChevron = false}: {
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
        paddingVertical: 18,
        paddingHorizontal: 16,
        borderBottomWidth: 0.5,
        borderBottomColor: "#333",
      }}>
      <Text style={{color: "#999", fontSize: 15}}>{label}</Text>
      <View style={{flexDirection: "row", alignItems: "center", gap: 8}}>
        <Text style={{color: "#E8E8E8", fontSize: 15}}>{value || "---"}</Text>
        {showChevron && <Icon name="chevron-right" size={16} color="#555" />}
      </View>
    </TouchableOpacity>
  )
}

export default function DeviceInfoScreen() {
  const {goBack} = useNavigationHistory()

  const deviceModel = useGlassesStore((state) => state.deviceModel)
  const bluetoothName = useGlassesStore((state) => state.bluetoothName)
  const buildNumber = useGlassesStore((state) => state.buildNumber)
  const fwVersion = useGlassesStore((state) => state.fwVersion)
  const btMacAddress = useGlassesStore((state) => state.btMacAddress)
  const appVersion = useGlassesStore((state) => state.appVersion)
  const serialNumber = useGlassesStore((state) => state.serialNumber)
  const [defaultWearable] = useSetting(SETTINGS.default_wearable.key)

  const deviceName = bluetoothName || defaultWearable || "Even G1"

  const handleUnpair = () => {
    showAlert("Unpair Even G1", "Are you sure you want to unpair your glasses? This will forget the device.", [
      {text: "Cancel", style: "cancel"},
      {
        text: "Unpair",
        style: "destructive",
        onPress: () => CoreModule.forget(),
      },
    ])
  }

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Device Info" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden", marginTop: 16}}>
          <InfoRow label="Device Name" value={deviceName} />
          <InfoRow label="Model Number" value={deviceModel || "Even G1"} />
          <InfoRow label="Software Version" value={buildNumber ? `V ${buildNumber}` : undefined} />
          <InfoRow label="Firmware Version" value={fwVersion ? `V ${fwVersion}` : undefined} />
          <InfoRow label="Serial Number" value={serialNumber} />
          <InfoRow label="Bluetooth MAC" value={btMacAddress} />
          <InfoRow label="Warranty Period" value="---" />
        </View>

        {/* Unpair Button */}
        <TouchableOpacity
          onPress={handleUnpair}
          style={{
            backgroundColor: "#2C2C2E",
            borderRadius: 12,
            padding: 16,
            alignItems: "center",
            marginTop: 24,
          }}>
          <Text style={{color: "#FF6B6B", fontSize: 15, fontWeight: "500"}}>Unpair Even G1</Text>
        </TouchableOpacity>
      </ScrollView>
    </Screen>
  )
}
