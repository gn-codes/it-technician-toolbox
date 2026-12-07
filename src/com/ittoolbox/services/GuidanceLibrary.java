package com.ittoolbox.services;

import java.util.List;

/** Static troubleshooting guidance for common problems. Nothing here is executed by the app. */
public final class GuidanceLibrary {
    public record Topic(String title, String text) {
        @Override
        public String toString() {
            return title;
        }
    }

    private static final String NOTE = "\n\nNote: every step above is for you to do manually. "
            + "This app only reads information and never changes your system.";

    private static final List<Topic> TOPICS = List.of(
            new Topic("No internet connection",
                    "Work from the PC outwards:\n\n"
                            + "1. Check the physical connection: cable plugged in, Wi-Fi turned on, airplane mode off.\n"
                            + "2. Run 'Network Diagnostics > Show IP Configuration'. An address starting with 169.254 means the PC "
                            + "did not get settings from the router (DHCP).\n"
                            + "3. Run 'Troubleshooting Tools > Default gateway reachability'. If the router does not answer, the "
                            + "problem is local (Wi-Fi, cable, router).\n"
                            + "4. Run 'Network Diagnostics > Check Internet Connectivity' to see whether the problem is the "
                            + "connection or DNS.\n"
                            + "5. Restart the router and modem, wait two minutes, and test again.\n"
                            + "6. Try another device on the same network to see whether the problem is only this PC." + NOTE),
            new Topic("Connected, but websites will not load",
                    "This usually points to DNS or a proxy:\n\n"
                            + "1. Run 'Check Internet Connectivity'. If it says the internet is reachable by IP but DNS fails, "
                            + "DNS is the problem.\n"
                            + "2. Use 'DNS Lookup' on a site such as example.com and compare with 'Ping' on an IP address such as 8.8.8.8.\n"
                            + "3. Check 'Proxy configuration' for a proxy you do not expect.\n"
                            + "4. Change the DNS servers in your adapter settings (for example to your router or your ISP's servers).\n"
                            + "5. Technicians often flush the DNS cache with 'ipconfig /flushdns' in a terminal. "
                            + "This app does not run it for you." + NOTE),
            new Topic("Cannot reach one specific server or website",
                    "1. Use 'Ping' with the server's name. If it says the name could not be resolved, check the spelling and DNS.\n"
                            + "2. Ping the server's IP address, if you know it. Reply = the server is reachable; "
                            + "no reply may only mean ping is blocked.\n"
                            + "3. If other websites work, the problem is likely with that server or a firewall, not your PC.\n"
                            + "4. Check 'Proxy configuration' and 'Windows Firewall state'.\n"
                            + "5. Try from another network (for example a phone hotspot) to rule out your own network." + NOTE),
            new Topic("Computer is running slowly",
                    "1. Run 'Memory usage'. Above 90% in normal use means too many programs or too little RAM.\n"
                            + "2. Run 'Top memory-using processes' and close or uninstall what you do not need.\n"
                            + "3. Run 'Disk space'. A drive with very little free space slows Windows down.\n"
                            + "4. Restart the PC; a PC that has run for weeks often benefits.\n"
                            + "5. In Task Manager > Startup apps, disable programs you do not need at start-up.\n"
                            + "6. Check for Windows updates and for malware using Windows Security." + NOTE),
            new Topic("Low disk space",
                    "1. Run 'Disk space' to see which drive is low.\n"
                            + "2. Open Settings > System > Storage to see what is using space.\n"
                            + "3. Empty the Recycle Bin and uninstall programs you no longer use.\n"
                            + "4. Move large photos, videos and downloads to an external drive or cloud storage.\n"
                            + "5. Aim to keep at least 15% of the drive free." + NOTE),
            new Topic("Windows or an app behaves strangely",
                    "This app cannot repair Windows, but it can help you collect facts:\n\n"
                            + "1. Run the PC Information summary and 'Detailed System Info' and save a report.\n"
                            + "2. Restart the PC and check whether the problem remains.\n"
                            + "3. Check Windows Update for pending updates.\n"
                            + "4. Technicians often run 'sfc /scannow' from an administrator terminal to check system files. "
                            + "It is a repair tool, so this app does not run it. Use it yourself only if you are comfortable doing so.\n"
                            + "5. Attach the saved report when asking another technician for help." + NOTE));

    private GuidanceLibrary() {
    }

    public static List<Topic> topics() {
        return TOPICS;
    }
}
