const { FigmaAppPack } = require('@electron-forge/core');

module.exports = {
  packagerConfig: {
    osxNotarize: false,
    linux: { target: 'deb', arch: ['x64'] },
    win: { target: ['portable'] },
    mac: { target: [ 'dmg' ] }
  },
  rebuildConfig: {},
  makers: [
    {
      name: '@electron-forge/maker-squirrel',
      config: {}
    },
    {
      name: '@electron-forge/maker-zip',
      platforms: ['darwin']
    },
    {
      name: '@electron-forge/maker-deb',
      config: {}
    },
    {
      name: '@electron-forge/maker-rpm',
      config: {}
    }
  ],
  plugins: []
};
