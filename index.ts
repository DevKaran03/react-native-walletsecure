import { NativeModules, Platform } from "react-native";

const LINKING_ERROR =
  `The package 'react-native-walletsecure' doesn't seem to be linked.\n` +
  Platform.select({
    ios: "iOS isn't implemented yet.",
    default:
      "Make sure to rebuild the app after installing the package and check Android logs.",
  });

type PromptOptions = {
  title: string;
  subtitle?: string;
  description?: string;
  negativeButtonText?: string;
};

type WalletSecureType = {
  storeKey(
    alias: string,
    secret: string,
    prompt: PromptOptions,
    allowDeviceCredential?: boolean
  ): Promise<boolean>;

  retrieveKey(
    alias: string,
    prompt: PromptOptions,
    allowDeviceCredential?: boolean
  ): Promise<string | null>;

  hasKey(alias: string): Promise<boolean>;

  deleteKey(alias: string): Promise<boolean>;
};

const WalletSecure: WalletSecureType = NativeModules.WalletSecure
  ? NativeModules.WalletSecure
  : (new Proxy(
      {},
      {
        get() {
          throw new Error(LINKING_ERROR);
        },
      }
    ) as WalletSecureType);

export default WalletSecure;
export type { PromptOptions };
