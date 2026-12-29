# The thumbnail of the portrait film, 1080 x 1920. Few words, large; YouTube shows a 4:5 crop in places, so all that matters is between y 285 and 1635.
import ads,film_portrait as f,cv2
from PIL import Image
f.W,f.H=1080,1920; f.SH.clear()
o=cv2.cvtColor(cv2.imread('bg/night-030.jpg'),cv2.COLOR_BGR2RGB)
ads.globe(o,540,1050,930)
ads.words(o,['The weather on','a living globe.'],540,320,126,anchor='m')
ads.words(o,['WeatherAPP Libre'],540,1490,84,anchor='m')
i=Image.fromarray(o); i.save('ads/youtube-thumbnail-portrait.jpg',quality=93,subsampling=0); print(i.size)
i.resize((540,960)).save('t.jpg')
